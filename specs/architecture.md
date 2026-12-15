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
│  TrackingController│ │ Use Cases │ │  Domain Repository │
│  (Business Logic)  │ │           │ │  Interfaces        │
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
│                    └─────────────────────┘                   │
└──────────────────────────────────────────────────────────────┘
                             │
┌────────────────────────────▼────────────────────────────────┐
│                   Service Layer                              │
│  ┌─────────────────────────────────────────────────────┐    │
│  │           WalkTrackingService (Foreground)           │    │
│  │  - GPS Tracking  - Notification - DB Updates         │    │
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
TrackingController.startTracking()
    ↓
StartWalkUseCase.execute()
    ↓
WalkRepositoryImpl.startWalk()
    ↓
[Проверка: есть ли активная прогулка?]
    ├─ Нет → создать новую CurrentWalk
    └─ Да → stopWalk() → создать новую CurrentWalk
    ↓
WalkDao.insert() → Table: walks
    ↓
MainViewModel.startService()
    ↓
WalkTrackingService.onCreate()
    ↓
LocationTracker.startTracking()
    ↓
Service переходит в Foreground режим
    ↓
Отображается уведомление
```

### 2. Обработка GPS-координат

```
LocationTracker получает update от GPS
    ↓
[Валидация: accuracy <= 100m?]
    ├─ Нет → игнорировать
    └─ Да → продолжить
    ↓
TrackingController.processLocationUpdate(location)
    ↓
[Расчет: haversineDistance от последней точки]
    ↓
[Валидация: distance >= 0.3m?]
    ├─ Нет → игнорировать
    └─ Да → продолжить
    ↓
Обновить MainUiState:
    - distance += newDistance
    - coordinates.add(location)
    ↓
WalkRepositoryImpl.updateCurrentWalk()
    ↓
WalkDao.insert() → Table: walks (upsert)
```

### 3. Остановка отслеживания

```
User нажимает "Остановить"
    ↓
MainViewModel.toggleTracking()
    ↓
TrackingController.stopTracking()
    ↓
StopWalkUseCase.execute()
    ↓
WalkRepositoryImpl.stopWalk()
    ↓
[Получить CurrentWalk из таблицы walks]
    ↓
[Создать Walk с endTime, duration]
    ↓
AllWalkDao.insert() → Table: all_walks
    ↓
[Проверка: walks.count >= 10?]
    ├─ Да → AllWalkDao.deleteOldestWalk()
    └─ Нет → ничего не делать
    ↓
WalkDao.deleteAll() → очистить таблицу walks
    ↓
MainViewModel.stopService()
    ↓
WalkTrackingService.stop()
    ↓
Удаление из Foreground режима
    ↓
Навигация на Journal Screen
```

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
AllWalkDao.getAllWalksSorted()
    ↓
Flow<List<AllWalkEntity>>
    ↓
Converters → List<Walk> (Domain)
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
AllWalkDao.getWalkById(walkId)
    ↓
AllWalkEntity → Walk (Domain)
    ↓
WalkDetailUiState(walk = domainWalk)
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
Filtering (accuracy, distance)
    ↓
WalkRepositoryImpl.updateCurrentWalk()
    ↓
WalkDao.insert() → Table: walks
    ↓
Уведомление обновляется (distance, duration)
    ↓
[Приложение снова открыто]
    ↓
MainViewModel подписывается на observeCurrentWalk()
    ↓
Flow обновляет MainUiState
    ↓
UI показывает актуальную статистику
```

## Взаимодействие компонентов

### MainViewModel ↔ TrackingController

```
┌─────────────────┐           ┌──────────────────┐
│  MainViewModel  │           │ TrackingController│
│                 │           │                  │
│ - Service Life- │           │ - Business Logic │
│   cycle Mgmt    │◄─────────►│                  │
│ - Timer Update  │  Calls    │ - toggleTracking │
│ - Location Sub  │           │ - startTracking  │
│ - UI State      │           │ - stopTracking   │
│                 │           │ - processLocation│
└─────────────────┘           │ - updateDuration │
                              └──────────────────┘
```

**Назначение разделения:**
- MainViewModel: Android-специфичные задачи (service, timer, lifecycle)
- TrackingController: чистая бизнес-логика (расче��ы, преобразования)
- TrackingController легко тестируется (24 unit теста)

### Repository ↔ Database

```
┌─────────────────────┐         ┌──────────────────┐
│ WalkRepositoryImpl  │         │  Room Database   │
│                     │         │                  │
│ - startWalk()       │────────►│ - WalkDao        │
│ - stopWalk()        │         │   (table: walks) │
│ - getWalks()        │────────►│ - AllWalkDao     │
│ - getCurrentWalk()  │────────►│   (table:        │
│ - observeCurrent()  │         │    all_walks)    │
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
    └─► @Inject WalkDetailViewModel → Detail Screen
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
    │ START   │ ← Создается CurrentWalk
    └────┬────┘
         │ Service запущен, GPS активен
         ↓
    ┌─────────────┐
    │ TRACKING    │ ← Запись координат, обновление статистики
    └────┬────────┘
         │ User нажимает "Остановить"
         ↓
    ┌─────────┐
    │ STOPPED │ ← Walk сохранен в all_walks
    └─────────┘
```

### Жизненный цикл данных

```
CurrentWalk (table: walks)
    ↓ [активная прогулка, быстрые обновления]
    ↓ [при stopWalk()]
AllWalk (table: all_walks)
    ↓ [история, чтение для UI]
    ↓ [при достижении 10 записей]
Oldest Walk deleted
```

## Обработка ошибок

### Ошибки GPS

```
GPS недоступен
    ↓
[Проверка: permissions granted?]
    ├─ Нет → Показать сообщение об ошибке
    └─ Да → Проверить location services
              ↓
         [GPS включен?]
              ├─ Нет → Запросить разрешение на Location
              └─ Да → Ожидание первого update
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
- Максимум 10,000 координат на прогулку
- Максимум 1 активная прогулка

### Возможности расширения

- Увеличение лимита прогулок (изменить константу)
- Добавление облачной синхронизации
- Поддержка нескольких профилей
- Экспорт данных (GPX, CSV)
- Кастомные цели (шаги, калории, карта)
