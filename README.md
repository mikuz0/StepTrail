# StepTrail — Трекер прогулок

Android-приложение для отслеживания прогулок с записью GPS-данных в реальном времени.

![Platform](https://img.shields.io/badge/platform-Android-blue.svg)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-purple.svg)
![Compose](https://img.shields.io/badge/Compose-1.7.2-green.svg)
![Min SDK](https://img.shields.io/badge/min%20SDK-26-lightgrey.svg)

## 📱 Возможности

### Главный экран
- Большая кнопка **«Старт / Стоп»** для управления трекингом
- Отображение в реальном времени:
  - Текущая скорость (км/ч)
  - Средняя скорость (км/ч)
  - Пройденная дистанция (км)
  - Длительность прогулки (чч:мм:сс)
- Индикатор статуса GPS (NO_PERMISSION / GPS_OFF / SEARCHING / WEAK_SIGNAL / ACTIVE / STALE)
- Точность GPS (accuracyMeters)
- Возраст последнего фикса (lastFixAgeSeconds)
- Источник геолокации (provider)
- Флаг mock-локации (isMockLocation)
- Счётчики точек: всего / использовано / отфильтровано
- Foreground-уведомление во время записи

### Журнал прогулок
- Список последних 10 прогулок, отсортированный по дате (новые — первыми)
- Карточки с краткой информацией: дата, дистанция, длительность, скорости
- Экран деталей: полная информация о завершённой прогулке
- Пустое состояние с подсказкой для нового пользователя

### Расчёты
- Дистанция по формуле Haversine между GPS-точками, использованными для расчёта (usedForDistance=true)
- Порог точности **100 м** — точки с accuracy > 100 м получают разметку LOW_ACCURACY, но сохраняются
- Расстояние < **0.3 м** — разметка SMALL_STEP, все точки сохраняются
- Фикс старше **30 с** — разметка STALE, все точки сохраняются
- Средняя скорость = дистанция / время движения
- Максимальная скорость обновляется сервисом

## 🏗 Архитектура

Проект построен по принципам **Clean Architecture** + **MVVM**:

```
com.pandakind.steptrail
├── ui/                    # Jetpack Compose экраны
│   ├── main/              # Главный экран (трекинг)
│   ├── journal/           # Журнал прогулок
│   └── detail/            # Детали прогулки
├── domain/                # Бизнес-логика
│   ├── model/             # Walk, TrackPoint, PointQuality, PointReason
│   ├── repository/        # WalkRepository (интерфейс)
│   └── usecase/           # StartWalk, StopWalk, GetWalks...
├── data/                  # Реализации
│   ├── local/             # Room: Database, DAO, Entities
│   │   ├── entity/        # WalkEntity, TrackPointEntity
│   │   └── converters/    # DateConverters, PointQualityConverter
│   ├── repository/        # WalkRepositoryImpl
│   └── location/          # LocationTracker, PointQualityClassifier
├── service/               # WalkTrackingService (foreground)
├── di/                    # Hilt-модули
└── util/                  # Haversine, форматтеры
```

### Стек технологий

| Компонент | Технология |
|-----------|-----------|
| UI | Jetpack Compose, Material 3 |
| Навигация | Navigation Compose |
| DI | Hilt (KSP) |
| Хранение | Room Database (version 2) |
| Геолокация | FusedLocationProviderClient |
| Асинхронность | Kotlin Coroutines + Flow |
| Фоновый трекинг | Foreground Service (location) |

## 📦 Зависимости

- **AGP** 8.6.0
- **Kotlin** 2.0.21
- **Compose BOM** 2024.09.00
- **Hilt** 2.51.1
- **Room** 2.6.1
- **Navigation Compose** 2.8.4
- **Play Services Location** 21.1.0

## 🛠 Сборка и запуск

### Требования
- Android Studio (актуальная версия)
- Android SDK (путь указан в `local.properties`)
- `compileSdk = 34`, `minSdk = 26`

### Команды

```bash
# Сборка debug-версии
./gradlew :app:assembleDebug

# Установка на устройство
./gradlew :app:installDebug

# Запуск тестов
./gradlew :app:testDebugUnitTest
```

## 📝 Структура пакетов

| Пакет | Назначение |
|-------|-----------|
| `ui/` | Compose-композиции, ViewModels, UI-состояния |
| `domain/` | Модели (Walk, TrackPoint, PointQuality), интерфейсы репозиториев, use cases |
| `data/` | Room, реализация репозитория, LocationTracker, PointQualityClassifier |
| `service/` | Foreground Service для GPS-трекинга |
| `di/` | Hilt-модули для DI |
| `util/` | Утилиты: Haversine, конвертеры, форматтеры |

## 🔐 Разрешения

Приложение запрашивает следующие разрешения:

| Разрешение | Назначение |
|------------|-----------|
| `ACCESS_FINE_LOCATION` | Точная геолокация (GPS) |
| `ACCESS_COARSE_LOCATION` | Приблизительная геолокация |
| `FOREGROUND_SERVICE` | Фоновый сервис |
| `FOREGROUND_SERVICE_LOCATION` | Фоновый сервис геолокации |
| `POST_NOTIFICATIONS` | Уведомления (Android 13+) |

## 📐 Дизайн

- **Material 3** с кастомной цветовой схемой
- Основной цвет: зелёный `#2E7D32`
- Вторичный цвет: графит `#263238`
- Поддержка тёмной темы и динамических цветов (Android 12+)

## 🧪 Тестирование

Проект включает **96 unit-тестов** и **40 instrumented-тестов** (всего 136):

| Слой | Фреймворк | Кол-во тестов |
|------|-----------|---------------|
| Util (Haversine, Speed, Converters) | JUnit 4 | 35 |
| PointQualityClassifier | JUnit 4 | 10 |
| Domain UseCases | JUnit 4 + mockk + turbine | 11 |
| Data Layer (Repository) | JUnit 4 + mockk + turbine | 17 |
| UI State (MainUiState) | JUnit 4 | 10 |
| ViewModel (Main, Detail, Journal) | JUnit 4 + mockk | 13 |
| Compose UI (Main, Journal, Detail) | UI Testing | 25 |
| Room DAO (in-memory) | JUnit 4 + Room Testing | 16 |

### Запуск тестов
```bash
# Unit tests (быстро, без устройства):
./gradlew :app:testDebugUnitTest

# Instrumented tests (требуют device/emulator):
./gradlew :app:connectedDebugAndroidTest
```

### Покрытие
- ✅ Чистая бизнес-логика (LocationUtils, Converters, PointQualityClassifier)
- ✅ Repository с моками DAO
- ✅ Use Cases (полное покрытие)
- ✅ ViewModel с моками UseCases
- ✅ Compose UI статические тесты
- ✅ Room in-memory database (DAO)
- ⏳ Foreground Service (сложно тестировать изолированно)
- ⏳ Navigation Compose (следующий шаг)

## ⚠️ Известные ограничения

1. **Максимум 10 прогулок** — при превышении самая старая удаляется автоматически
2. **Расчёт макс. скорости** — обновляется сервисом во время трекинга
3. **Нет офлайн-режима** — требуется подключение к Google Play Services

## 📄 Лицензия

This project is licensed under the MIT License.

## 👤 Автор

StepTrail — трекер прогулок для Android.
