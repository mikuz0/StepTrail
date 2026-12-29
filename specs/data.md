# Data Layer — Слой данных

## Назначение

Data layer (слой данных) отвечает за хранение, извлечение и управление данными приложения. Он реализует интерфейсы репозиториев, определенные в domain слое, и работает с локальной базой данных Room. Также слой данных взаимодействует с GPS-модулем устройства для получения координат.

## Компоненты

### 1. База данных (Room Database)

Приложение использует SQLite через библиотеку Room для постоянного хранения данных.

**Настройки базы данных:**
- **Имя базы данных:** steptrail_database
- **Версия:** 2
- **Тип:** одиночный экземпляр (singleton) через Hilt DI
- **fallbackToDestructiveMigration:** временно включён (из-за KSP-проблемы с поиском Migration-класса). После исправления KSP нужно заменить на addMigrations(MIGRATION_1_2).

#### Миграция v1→v2

Миграция добавляет 9 новых колонок в таблицу `track_points`:
- fixTime (Long) — время фиксации спутником (location.time)
- elapsedRealtimeNanos (Long) — монотонное время (location.elapsedRealtimeNanos)
- receivedAt (Long) — время получения в приложении (System.currentTimeMillis())
- provider (String) — источник GPS (location.provider)
- isMock (Boolean) — признак mock-провайдера (location.isFromMockProvider)
- rawSpeed (Float) — сырая скорость от системы (location.speed)
- quality (String) — качество точки (PointQuality enum)
- reasons (Int) — битовая маска причин (PointReason)
- usedForDistance (Boolean) — участвует ли в расчёте дистанции

**Таблицы:**

#### walks

Хранит информацию о прогулках (активных и завершённых).

| Колонка | Тип | Описание |
|---------|-----|----------|
| id | INTEGER (PRIMARY KEY AUTOINCREMENT) | Уникальный идентификатор |
| startDate | INTEGER | Время начала (timestamp в мс) |
| durationSeconds | INTEGER | Длительность в секундах |
| distanceMeters | REAL | Накопленная дистанция в метрах |
| avgSpeedMps | REAL | Средняя скорость (м/с) |
| maxSpeedMps | REAL | Максимальная скорость (м/с) |
| isCompleted | INTEGER | 0 = активная, 1 = завершённая |

#### track_points

Хранит все GPS-точки, записанные во время прогулки. Связь 1:N с walks через foreignKey (CASCADE delete).

| Колонка | Тип | Описание |
|---------|-----|----------|
| id | INTEGER (PRIMARY KEY AUTOINCREMENT) | Уникальный идентификатор |
| walkId | INTEGER (FK → walks.id) | ID прогулки |
| latitude | DOUBLE | Широта |
| longitude | DOUBLE | Долгота |
| accuracy | REAL | Точность GPS (метры) |
| timestamp | INTEGER | Время фиксации (timestamp в мс) |
| speed | REAL | Вычисленная скорость (м/с) |
| fixTime | INTEGER | Время фиксации спутником (location.time) |
| elapsedRealtimeNanos | INTEGER | Монотонное время (наносекунды) |
| receivedAt | INTEGER | Время получения в приложении |
| provider | TEXT | Источник GPS |
| isMock | INTEGER | Признак mock-провайдера |
| rawSpeed | REAL | Сырая скорость от системы |
| quality | TEXT | Качество точки (PointQuality enum) |
| reasons | INTEGER | Битовая маска причин (PointReason) |
| usedForDistance | INTEGER | Участвует ли в расчёте дистанции |

**Индексы:** индекс по walkId для быстрого поиска точек прогулки.

### 2. Data Access Object (DAO)

WalkDao предоставляет методы для взаимодействия с таблицами базы данных.

**Методы для таблицы walks:**
- **insertWalk()** — вставляет новую прогулку (ON CONFLICT IGNORE)
- **updateWalk()** — обновляет существующую прогулку
- **deleteWalk()** — удаляет прогулку и связанные точки (CASCADE)
- **getAllWalks()** — Flow всех прогулок, отсортированных по дате (новые первыми)
- **getCurrentWalk()** — Flow активной (не завершённой) прогулки
- **getWalkById()** — Flow прогулки по ID
- **deleteOldestWalks()** — удаляет старые прогулки, оставляя maxWalks последних
- **getWalkCount()** — Flow количества прогулок

**Методы для таблицы track_points:**
- **insertTrackPoint()** — вставляет одну точку трека
- **insertTrackPoints()** — пакетная вставка списка точек
- **deleteTrackPointsForWalk()** — удаляет все точки прогулки
- **setMaxSpeed()** — обновляет максимальную скорость прогулки

**Методы аналитики точек:**
- **getTrackPointsOrdered()** — Flow всех точек прогулки, упорядоченных по elapsedRealtimeNanos
- **getTrackPointCount()** — Flow общего количества точек
- **getUsedPointCount()** — Flow количества точек, использованных для дистанции
- **getFilteredPointCount()** — Flow количества отфильтрованных точек
- **getQualityCounts()** — Flow счётчиков по качеству (QualityCount: quality + count)
- **getPointsByReason()** — Flow количества точек с указанной причиной (битовая маска)

### 3. Entity и конвертеры

#### WalkEntity

Объект-карта для Room. Преобразует доменную сущность Walk в формат базы данных.

**Поля:** id, startDate (Date), durationSeconds, distanceMeters, avgSpeedMps, maxSpeedMps, isCompleted.

#### TrackPointEntity

Объект-карта для Room. Преобразует доменную сущность TrackPoint в формат базы данных.

**Поля:** id, walkId, latitude, longitude, accuracy, timestamp (Date), speed, fixTime, elapsedRealtimeNanos, receivedAt, provider, isMock, rawSpeed, quality, reasons, usedForDistance.

**Связь:** foreignKey на WalkEntity (walkId → walks.id, onDelete = CASCADE).

#### DateConverters

Класс конвертеров для Room, преобразующий типы, которые Room не поддерживает нативно:
- **Long → Date** и обратно (для хранения timestamp)

#### PointQualityConverter

Объект-конвертер для Room: PointQuality ↔ String.
- **fromString()** — преобразует строку из БД в PointQuality enum (по умолчанию GOOD)
- **toString()** — преобразует PointQuality в текстовое представление

### 4. LocationTracker

Обёртка над FusedLocationProviderClient для получения GPS-координат.

**КЛЮЧЕВОЕ ИЗМЕНЕНИЕ (v2):**
- ВСЕ локации эмитируются в `_trackPointFlow` — никакие точки не отбрасываются.
- Фильтрация применяется только как разметка качества через `PointQualityClassifier`.
- SharedFlow с параметрами: `replay=1`, `extraBufferCapacity=1`, `onBufferOverflow=BufferOverflow.DROP_OLDEST` (как в 59766a6).
- `requestLocationUpdates()` вызывается ДО `launch { collect }` — порядок исключает гонку подписки.
- Батч точек сортируется по возрастанию времени.

**Параметры GPS:**
- Приоритет: PRIORITY_HIGH_ACCURACY
- Интервал запроса: 5 секунд
- Минимальный интервал: 3 секунды
- Минимальное расстояние: 0 м (не фильтровать)
- waitForAccurateLocation: false

**Потоки:**
- **locationFlow** — Flow сырых Location для UI
- **trackPointFlow** — Flow TrackPoint со всеми полями и разметкой качества

**Методы:**
- **requestLocationUpdates()** — запрашивает обновления геолокации
- **removeLocationUpdates()** — останавливает получение геолокации
- **getLastLocation()** — возвращает последнюю известную геопозицию
- **reset()** — очищает кэш при старте новой прогулки

### 5. PointQualityClassifier

Единый классификатор качества GPS-точки. Чистая функция без побочных эффектов.

**Пороговые значения:**
- **ACCURACY_THRESHOLD_M = 100** — точки с accuracy > 100 м получают LOW_ACCURACY
- **MIN_DISTANCE_M = 0.3** — расстояние меньше → SMALL_STEP
- **STALE_THRESHOLD_SECONDS = 30** — фикс старше → STALE

**PointQuality enum:**
- **GOOD** — хорошая точка, используется для расчёта дистанции
- **LOW_ACCURACY** — низкая точность GPS (accuracy > 100 м)
- **SMALL_STEP** — слишком маленький шаг (< 0.3 м от последней использованной точки)
- **STALE** — устаревший фикс (последнее обновление > 30 с назад)
- **DUPLICATE** — дубликат (та же точка, что и предыдущая)

**PointReason битовая маска:**
- LOW_ACCURACY = 1 shl 0
- SMALL_STEP = 1 shl 1
- STALE = 1 shl 2
- DUPLICATE = 1 shl 3
- MOCK = 1 shl 4

**Результат классификации (ClassificationResult):**
- quality — основное качество (приоритет: STALE > LOW_ACCURACY > SMALL_STEP > MOCK > GOOD)
- reasons — битовая маска всех причин
- usedForDistance — участвует ли в расчёте дистанции
- speed — вычисленная скорость (м/с)

**Логика вычисления скорости:**
- Если location.speed > 0 — использует системную скорость
- Иначе вычисляет Haversine по elapsedRealtimeNanos (или fixTime как fallback)

### 6. WalkRepositoryImpl

Реализация интерфейса WalkRepository из domain слоя.

**Логика реализации:**

#### startWalk()
1. Проверяет наличие активной прогулки через getCurrentWalk()
2. Если активная прогулка найдена — принудительно завершает её (устанавливает isCompleted=1)
3. Создаёт новую запись WalkEntity с текущим временем
4. Вставляет запись в таблицу walks

#### stopWalk()
1. Получает прогулку по ID
2. Устанавливает isCompleted = 1
3. Не вызывает deleteOldestWalks (это делает finishWalk)

#### finishWalk()
1. Получает прогулку по ID
2. Обновляет все поля: durationSeconds, distanceMeters, avgSpeedMps, isCompleted
3. Вызывает deleteOldestWalks(10) для ротации старых прогулок

#### saveTrackPoint() / saveTrackPoints()
- Сохраняет одну или пакет точек трека через DAO
- Точки сохраняются без фильтрации — все эмитируемые точки пишутся в БД

#### Методы аналитики точек
- **getTrackPointCount()** — общее количество точек прогулки
- **getUsedPointCount()** — количество точек, использованных для дистанции
- **getFilteredPointCount()** — количество отфильтрованных точек
- **getQualityCounts()** — счётчик точек по качеству
- **getPointsByReason()** — количество точек с указанной причиной

#### getWalks()
1. Запрашивает все записи из walks
2. Фильтрует только завершённые (isCompleted == 1)
3. Возвращает отсортированный список (Flow)

#### getCurrentWalk() / getWalkById()
1. Подписывается на таблицу walks
2. Возвращает текущую активную прогулку / прогулку по ID

**Ограничение хранилища:**
- В finishWalk() вызывается deleteOldestWalks(10)
- Гарантирует, что в базе всегда не более 10 завершённых прогулок

## Зависимости

Data layer зависит от:
- **Room** — ORM для работы с SQLite
- **Domain layer** — реализует интерфейсы репозиториев
- **Hilt** — внедрение зависимостей (Application context, Database instance)
- **Coroutines + Flow** — асинхронные операции
- **Google Play Services (FusedLocationProviderClient)** — получение GPS-координат

## Тестирование

- **WalkDaoTest** (14 instrumented тестов) — проверка работы с базой данных через реальную базу Room в памяти
- **WalkRepositoryImplTest** (17 unit тестов) — проверка бизнес-логики репозитория с моками
- **DateConvertersTest** (9 unit тестов) — проверка конвертации Date ↔ Long для Room
- **ConvertersTest** (6 unit тестов) — проверка Entity ↔ Domain конвертации (включая TrackPoint v2)
- **PointQualityClassifierTest** (10 unit тестов) — проверка классификации качества точек
- **MainUiStateTest** (10 unit тестов) — проверка MainUiState и GpsStatus

Всего: **66 тестов** слоя данных.
