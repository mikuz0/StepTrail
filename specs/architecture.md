# Архитектура и потоки данных

## Общая архитектура

Приложение StepTrail построено на принципах **Clean Architecture** с использованием паттерна **MVVM** (Model-View-ViewModel). Архитектура обеспечивает четкое разделение ответственности, тестируемость и поддерживаемость кода.

### Слои приложения

```
┌─────────────────────────────────────────────────────────────┐
│                    UI Layer (Compose)                       │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────────┐  │
│  │ Main Screen  │  │ Journal      │  │  Detail Screen   │  │
│  │ MainViewModel│  │ Screen       │  │                  │  │
│  │              │  │ JournalViewModel│ │ WalkDetailViewModel││
│  └──────┬───────┘  └──────┬───────┘  └────────┬─────────┘  │
└─────────┼──────────────────┼────────────────────┼───────────┘
          │                  │                    │
          └──────────────────┼────────────────────┘
                             │
                    ┌────────▼────────┐
                    │  Navigation     │
                    │  Compose        │
                    └────────┬────────┘
                             │
          ┌──────────────────┼──────────────────┐
          │                  │                  │
┌─────────▼──────────┐ ┌────▼──────┐ ┌─────────▼──────────┐
│  MainViewModel     │ │ Use Cases │ │  Domain Repository │
│  (UI Logic)        │ │           │ │  Interfaces        │
└─────────┬──────────┘ └────┬──────┘ └─────────┬──────────┘
          │                  │                  │
          └──────────────────┼──────────────────┘
                             │
┌────────────────────────────▼────────────────────────────────┐
│                     Data Layer                               │
│  ┌──────────────────┐  ┌──────────────┐  ┌───────────────┐  │
│  │ WalkRepository   │  │ Location     │  │   Room        │  │
│  │ Impl             │  │ Tracker      │  │   Database    │  │
│  └────────┬─────────┘  └──────┬───────┘  └───────┬───────┘  │
│           │                   │                   │         │
│           └───────────────────┼───────────────────┘         │
│                               │                              │
│                    ┌──────────▼──────────┐                   │
│                    │  Converters & DAO   │                   │
│                    │  PointQualityConv.  │                   │
│                    └─────────────────────┘                   │
└──────────────────────────────────────────────────────────────┘
                             │
┌────────────────────────────▼────────────────────────────────┐
│                   Service Layer                              │
│  ┌─────────────────────────────────────────────────────┐    │
│  │           WalkTrackingService (Foreground)           │    │
│  │  - GPS Tracking  - Notification - DB Updates         │    │
│  │  - Finalization  - Flush before stop                 │    │
│  └─────────────────────────────────────────────────────┘    │
└──────────────────────────────────────────────────────────────┘
```

## Потоки данных

### 1. Начало отслеживания прогулки

```
User нажимает "Начать отслеживание"
    ↓
MainViewModel.toggleTracking()
    ↓
StartWalkUseCase.execute()
    ↓
WalkRepositoryImpl.startWalk()
    ↓
[Проверка: есть ли активная прогулка?]
    ├─ Нет → создать новую WalkEntity
    └─ Да → updateWalk(isCompleted=1) → создать новую
    ↓
WalkDao.insert() → Table: walks
    ↓
MainViewModel.startTrackingService()
    ↓
WalkTrackingService.onCreate()
    ↓
Service запускает trackingJob (collect trackPointFlow)
    ↓
yield() → LocationTracker.requestLocationUpdates()
    ↓
Service переходит в Foreground режим
    ↓
Отображается уведомление
```

### 2. Обработка GPS-координат

```
LocationTracker получает update от GPS
    ↓
[Сортировка по возрастанию времени]
    ↓
PointQualityClassifier.classify(location, lastUsedPoint)
    ↓
[Определяет: quality, reasons, usedForDistance, speed]
    ↓
Создаётся TrackPoint со ВСЕМИ полями (16 полей)
    ↓
_trackPointFlow.tryEmit(trackPoint) — ВСЕ точки эмитируются
    ↓
WalkTrackingService.collect → saveTrackPoint в БД
    ↓
WalkDao.insertTrackPoint() → Table: track_points
    ↓
Обновление уведомления с GPS-статусом
```

**Классификация точек (PointQualityClassifier):**
- accuracy > 100 м → LOW_ACCURACY (не используется для дистанции)
- расстояние < 0.3 м → SMALL_STEP (не используется для дистанции)
- фикс > 30 с назад → STALE (не используется для дистанции)
- mock-локация → MOCK (используется для дистанции)
- Все точки сохраняются в БД — никакие не отбрасываются

### 3. Остановка отслеживания

```
User нажимает "Остановить"
    ↓
MainViewModel.toggleTracking()
    ↓
MainViewModel.stopTracking()
    ↓
cancel timerJob, staleCheckJob, locationJob
    ↓
stopTrackingService() → Intent ACTION_STOP
    ↓
WalkTrackingService.stopTracking():
    1. trackingJob?.cancel() — отмена коллектора (не join!)
    2. locationTracker.removeLocationUpdates()
    3. repository.updateMaxSpeed()
    4. repository.calculateDistanceFromPoints() — дистанция из БД
    5. repository.finishWalk() — сервис владеет финализацией
    6. stopForeground + stopSelf()
    ↓
MainViewModel обновляет UI (isTracking = false)
    ↓
Навигация на Journal Screen
```

**Ключевое изменение v2:**
- Сервис — единственный владелец финализации
- MainViewModel НЕ вызывает finishWalk (гонка устранена)
- Cancel trackingJob вместо join() — collect бесконечный, join() вызывал вечный deadlock

### 4. Отображение журнала прогулок

```
Journal Screen запускается
    ↓
JournalViewModel.onInit()
    ↓
GetWalksUseCase.execute()
    ↓
WalkRepositoryImpl.getWalks()
    ↓
WalkDao.getAllWalks() → Flow<List<WalkEntity>>
    ↓
Converters.toDomain() → List<Walk>
    ↓
JournalUiState(walks = domainWalks)
    ↓
Journal Screen отображает список карточек
```

### 5. Просмотр деталей прогулки

```
User кликает на карточку в Journal
    ↓
Navigation: "detail/{walkId}"
    ↓
WalkDetailViewModel.onInit(walkId)
    ↓
GetWalkByIdUseCase.execute(walkId)
    ↓
WalkDao.getWalkById(walkId) → WalkEntity
    ↓
Converters.toDomain() → Walk
    ↓
[Расчет: avgSpeed = distance / duration]
    ↓
Detail Screen отображает информацию
```

### 6. Фоновое отслеживание (Service Lifecycle)

```
Приложение свернуто / экран заблокирован
    ↓
WalkTrackingService продолжает работу
    ↓
LocationTracker получает GPS updates
    ↓
PointQualityClassifier.classify() — разметка качества
    ↓
WalkRepositoryImpl.saveTrackPoint() — все точки в БД
    ↓
Уведомление обновляется (GPS-статус, точность)
    ↓
[Приложение снова открыто]
    ↓
MainViewModel подписывается на locationTracker.locationFlow
    ↓
UI обновляется из сырых данных локации
```

## Взаимодействие компонентов

### MainViewModel ↔ WalkTrackingService

```
┌─────────────────┐           ┌──────────────────────┐
│  MainViewModel  │           │ WalkTrackingService  │
│                 │           │                      │
│ - Service Life- │           │ - Collect trackPoint │
│   cycle Mgmt    │──────────►│ - Save all points    │
│ - Timer Update  │  Intent   │ - Finalize walk      │
│ - Location Sub  │           │ - Update notification│
│ - GPS Status    │           │                      │
│                 │           │                      │
│  ◄──────────────│  Intent   │                      │
│ - Stop service  │           │                      │
└─────────────────┘           └──────────────────────┘
```

**Назначение разделения:**
- MainViewModel: Android-специфичные задачи (service, timer, lifecycle, UI)
- WalkTrackingService: чистый трекинг (сохранение точек, финализация)
- Устранена гонка финализации — сервис единственный владелец

### Repository ↔ Database

```
┌─────────────────────┐         ┌──────────────────┐
│ WalkRepositoryImpl  │         │  Room Database   │
│                     │         │                  │
│ - startWalk()       │────────►│ - WalkDao        │
│ - stopWalk()        │         │   (table: walks) │
│ - getWalks()        │────────►│ - TrackPoint     │
│ - getCurrentWalk()  │────────►│   (table:         │
│ - saveTrackPoint()  │────────►│    track_points) │
│ - finishWalk()      │         │                  │
└─────────────────────┘         └──────────────────┘
```

### DI Flow (Hilt)

```
StepTrailApplication (@HiltAndroidApp)
    ↓
HiltAppComponent (создается автоматически)
    ↓
    ├─► @Provides Database → all Repository
    │
    ├─► @Provides Dispatcher → Repository, UseCases
    │
    ├─► @Inject MainViewModel → Main Screen
    │
    ├─► @Inject JournalViewModel → Journal Screen
    │
    ├─► @Inject WalkDetailViewModel → Detail Screen
    │
    └─► @Provides LocationTracker → Service, VM
```

## Жизненные циклы

### Жизненный цикл прогулки

```
    ┌─────────┐
    │  IDLE   │ ← Пользователь не отслеживает
    └────┬────┘
         │ User нажимает "Начать"
         ↓
    ┌─────────┐
    │ START   │ ← Создается WalkEntity (isCompleted=0)
    └────┬────┘
         │ Service запущен, GPS активен
         ↓
    ┌─────────────┐
    │ TRACKING    │ ← Запись точек, обновление статистики
    │             │ ← Все точки с разметкой качества
    └────┬────────┘
         │ User нажимает "Остановить"
         ↓
    ┌─────────┐
    │ STOPPED │ ← WalkEntity (isCompleted=1) + flush точек
    └─────────┘
```

### Жизненный цикл данных

```
WalkEntity (table: walks)
    ↓ [активная прогулка, isCompleted=0]
    ↓ [при stopTracking → finishWalk]
WalkEntity (table: walks, isCompleted=1)
    ↓ [история, чтение для UI]
    ↓ [при достижении 10 записей]
Oldest Walk deleted (deleteOldestWalks)

TrackPointEntity (table: track_points)
    ↓ [все точки, 16 полей]
    ↓ [разметка качества, reasons bitmask]
    ↓ [usedForDistance — участвует в расчёте]
```

## Обработка ошибок

### Ошибки GPS

```
GPS недоступен
    ↓
[Проверка: permissions granted?]
    ├─ Нет → NO_PERMISSION
    └─ Да → Проверить location services
              ↓
         [GPS включен?]
              ├─ Нет → GPS_OFF
              └─ Да → Ожидание первого update → SEARCHING
              ↓
         [accuracy > 100м?]
              ├─ Да → WEAK_SIGNAL
              └─ Нет → ACTIVE
              ↓
         [fix > 30с назад?]
              └─ Да → STALE
```

### Ошибки Базы Данных

```
Database error (corruption, disk full)
    ↓
Try catch in RepositoryImpl
    ↓
Error propagated to ViewModel
    ↓
MainUiState.error = "Message"
    ↓
UI показывает Error Display
```

### Ошибки Навигации

```
Navigation to detail/{walkId}
    ↓
[WalkId exists in DB?]
    ├─ Да → Load and display
    └─ Нет → Show error / Navigate back
```

## Безопасность и конфиденциальность

### Локальное хранение

- Все данные хранятся на устройстве
- Нет внешних API вызовов
- Нет отправки аналитики или логов
- Нет рекламы

### Разрешения

- ACCESS_FINE_LOCATION — только для GPS
- FOREGROUND_SERVICE_LOCATION — только для фона
- POST_NOTIFICATIONS — только для уведомления

### Данные пользователя

- Пользователь полный владелец данных
- Нет синхронизации с облаком
- Нет миграции между устройствами
- Удаление приложения = удаление всех данных

## Масштабируемость

### Текущие ограничения

- Максимум 10 прогулок в истории
- Максимум 1 активная прогулка
- Все GPS-точки сохраняются (без лимита на количество)

### Возможности расширения

- Увеличение лимита прогулок (изменить константу)
- Добавление облачной синхронизации
- Поддержка нескольких профилей
- Экспорт данных (GPX, CSV)
- Кастомные цели (шаги, калории, карта)
