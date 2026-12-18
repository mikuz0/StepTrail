# Исправление бага "Поиск сигнала GPS" — ВЫПОЛНЕНО ✅

## Проблема

Приложение зависало с сообщением "Поиск сигнала GPS", даже когда GPS спутники были доступны.

## Причина

В `LocationTracker.processLocation()` была жёсткая фильтрация accuracy > 100m, которая вызывала `return` **ДО** `_locationFlow.tryEmit(location)`. 

Первая GPS-точка при включении GPS почти всегда имеет accuracy > 100m (поиск спутников). Это приводило к тому, что MainViewModel никогда не получал обновление и "зависал" на "Поиск сигнала GPS".

## Решение

### 1. Разделение понятий "сырые данные" и "качество данных"

Добавлен новый статус `GpsStatus.WEAK_SIGNAL`:
- **NO_PERMISSION** — разрешение не дано
- **SEARCHING** — нет НИКАКИХ данных от GPS
- **WEAK_SIGNAL** — сырые данные получены, но точность низкая (accuracy > 100m)
- **ACTIVE** — точность достаточна (accuracy <= 100m)

### 2. Эмисция ВСЕХ локации в UI

**Файл:** `LocationTracker.kt`

```kotlin
// ⚠️ ВСЕГДА эмитируем Location в UI, независимо от accuracy
_locationFlow.tryEmit(location)

// Фильтр по точности: для сохранения в БД используем accuracy <= 100m
if (location.accuracy > ACCURACY_THRESHOLD_M) {
    Log.d(TAG, "Skipping trackPoint save: accuracy=${location.accuracy} > $ACCURACY_THRESHOLD_M")
    return
}
```

### 3. Обновление UI статуса GPS

**Файл:** `MainViewModel.kt`

```kotlin
// ⚠️ Обновляем статус GPS на основе сырых данных, независимо от фильтрации
if (location.accuracy <= ACCURACY_THRESHOLD_M) {
    // Точность достаточна — показываем ACTIVE
    _uiState.update { it.copy(gpsStatus = GpsStatus.ACTIVE) }
} else {
    // Сырые данные есть, но точность низкая — показываем WEAK_SIGNAL
    _uiState.update { it.copy(gpsStatus = GpsStatus.WEAK_SIGNAL) }
}
```

### 4. lastLocationPoint обновляется ТОЛЬКО для accuracy <= 100m

```kotlin
// ⚠️ Обновляем lastLocationPoint ТОЛЬКО для точек с accuracy <= 100m
if (location.accuracy <= ACCURACY_THRESHOLD_M) {
    // Расчёт distance и обновление UI
    lastLocationPoint = currentPoint
    // ...
}
```

## Изменённые файлы

1. **MainUiState.kt** — добавлен `GpsStatus.WEAK_SIGNAL`
2. **LocationTracker.kt** — эмисция ВСЕХ локации в _locationFlow ДО фильтрации
3. **MainViewModel.kt** — обновление gpsStatus на основе сырых данных
4. **MainScreen.kt** — отображение WEAK_SIGNAL с жёлтым цветом
5. **Color.kt** — добавлен Yellow цвет
6. **strings.xml** — добавлена строка "GPS данные получены (низкая точность)"
7. **MainUiStateTest.kt** — добавлены тесты для WEAK_SIGNAL

## Результат

- UI показывает "Поиск сигнала GPS" только когда нет НИКАКИХ данных от GPS
- При получении локации с accuracy > 100m UI показывает "GPS данные получены (низкая точность)"
- UI показывает "GPS активен" при получении локации с accuracy <= 100m
- lastLocationPoint обновляется ТОЛЬКО для точек с accuracy <= 100m (точный расчёт distance)
- distance не накапливается для точек с accuracy > 100m

## Верификация

- [x] Сборка `./gradlew :app:assembleDebug` проходит ✅
- [x] Все тесты `./gradlew :app:testDebugUnitTest` проходят ✅
- [ ] Ручное тестирование на устройстве (требуется проверка)

## Сценарий ручного тестирования

1. Запустить приложение на устройстве
2. Нажать "Старт"
3. Проверить:
   - [ ] Сначала показывается "Поиск сигнала GPS…" (SEARCHING)
   - [ ] При первой локации с accuracy > 100m → "GPS данные получены (низкая точность)" (WEAK_SIGNAL, жёлтый)
   - [ ] При локации с accuracy <= 100m → "GPS активен" (ACTIVE, зелёный)
   - [ ] Дистанция начинается только после локации с accuracy <= 100m
4. Ходить с устройством
5. Проверить:
   - [ ] Дистанция увеличивается
   - [ ] Скорость отображается
   - [ ] Статус остаётся "GPS активен"
6. Остановить прогулку
7. Проверить:
   - [ ] Прогулка сохранена в журнале
   - [ ] Дистанция и длительность корректны
