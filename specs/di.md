# DI Layer — Внедрение зависимостей

## Назначение

DI layer (Dependency Injection) отвечает за создание и предоставление зависимостей компонентам приложения. Использует **Hilt** — библиотеку для внедрения зависимостей, построенную поверх Dagger. Hilt автоматически генерирует код для интеграции с Android-компонентами (Activity, Application, Service и т.д.).

## Архитектура DI

### Application Level

**StepTrailApplication** — основной класс Application, аннотированный @HiltAndroidApp.

**Назначение:**
- Инициализация Hilt для всего приложения
- Создание singleton-экземпляров, доступных на протяжении всего жизненного цикла
- Точка входа для DI-контейнера

### Hilt Модули

Hilt модули — это классы, которые определяют, как создавать и предоставлять зависимости.

#### DispatcherModule

**Назначение:** предоставляет CoroutineDispatcher для асинхронных операций.

**Компоненты:**
- **@IoDispatcher** — CoroutineDispatcher для I/O операций (работа с БД, сеть)
  - Используется через Dispatchers.IO
  - Применяется в Repository, Use Cases, Database операциях
  - Аннотация @Qualifier обеспечивает типобезопасность

**Пример использования:**
```kotlin
@Inject
@IoDispatcher
private val dispatcher: CoroutineDispatcher
```

#### DatabaseModule

**Назначение:** предоставляет экземпляр Room Database.

**Компоненты:**
- **StepTrailDatabase** — singleton экземпляр базы данных
  - Создается через Room.databaseBuilder()
  - Использует Application context
  - Имя базы: steptrail_database
  - Версия: 1

**Жизненный цикл:**
- Создается один раз при запуске приложения
- Живет на протяжении всего жизненного цикла приложения
- Предоставляется всем компонентам, которым нужна работа с БД

## Внедряемые зависимости

### Для UI Layer (ViewModels)

ViewModels получают зависимости через конструктор:

**MainViewModel:**
- TrackingController (бизнес-логика)
- WalkRepository (интерфейс для работы с данными)
- StartWalkUseCase, StopWalkUseCase (сценарии)
- @IoDispatcher (для корутин)

**JournalViewModel:**
- GetWalksUseCase (получение списка прогулок)
- WalkRepository (интерфейс)

**WalkDetailViewModel:**
- GetWalkByIdUseCase (получение конкретной прогулки)
- WalkRepository (интерфейс)

### Для Data Layer

**WalkRepositoryImpl:**
- WalkDao (интерфейс для работы с БД)
- AllWalkDao (интерфейс для истории)
- CoroutineDispatcher (для асинхронных операций)

**DateConverters:**
- Не требуют внедрения (статические методы)

### Для Service Layer

**WalkTrackingService:**
- Получает зависимости через Hilt Android Service integration
- Database instance
- Repository instance

## Жизненные циклы зависимостей

### Singleton (на весь жизненный цикл)
- StepTrailApplication
- StepTrailDatabase
- Dispatcher (IO)

### ViewModel Scoped
- MainViewModel
- JournalViewModel
- WalkDetailViewModel

### Per-Instance
- WalkRepositoryImpl (создается при необходимости)
- Use Cases (каждый раз новый экземпляр)

## Преимущества такой архитектуры

1. **Тестируемость.** Зависимости легко замокать в тестах.
2. **Четкая структура.** Каждый компонент знает, что ему нужно, без создания зависимостей вручную.
3. **Жизненные циклы.** Hilt автоматически управляет жизненными циклами singleton-объектов.
4. **Android-интеграция.** Автоматическая интеграция с Activity, Service, Application.
5. **Типобезопасность.** @Qualifier предотвращает путаницу между разными Dispatcher'ами.

## Тестирование DI

В тестах используется:
- **MockK** для мокирования зависимостей
- **Прямое создание** объектов с mock-зависимостями
- **Fake ViewModel** классы для UI-тестов

Hilt в instrumented тестах требует Android-контекста, поэтому для unit-тестов зависимости создаются вручную.
