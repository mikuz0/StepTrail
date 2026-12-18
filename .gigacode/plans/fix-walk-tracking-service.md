# Исправление критических ошибок WalkTrackingService — ВЫПОЛНЕНО ✅

## Выполненные исправления

### ✅ Error #1 (CRITICAL): stopTracking() вызывал stopSelf() дважды

**Проблема:**
- `stopSelf()` вызывался в `stopTracking()` сразу после `serviceScope.launch { ... }`
- Корутине не давалось времени на выполнение `repository.stopWalk()`
- `onDestroy()` вызывал `serviceScope.cancel()`, убивая корутину
- Прогулка оставалась "активной" навсегда

**Исправление в `WalkTrackingService.kt`:**
1. Убран дублирующий `stopSelf()` из `ACTION_STOP` handler
2. `stopForeground()` и `stopSelf()` перенесены внутрь корутины после завершения DB операций
3. Использован `withContext(Dispatchers.Main)` для корректного вызова UI-методов
4. Добавлена обработка ошибок (try-catch) с fallback на остановку сервиса

**Код:**
```kotlin
private fun stopTracking() {
    trackingJob?.cancel()
    locationTracker.removeLocationUpdates()
    
    serviceScope.launch {
        try {
            repository.updateMaxSpeed(currentWalkId, maxSpeedMps)
            repository.stopWalk(currentWalkId)
            
            withContext(Dispatchers.Main) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        } catch (e: Exception) {
            // Fallback в случае ошибки
            withContext(Dispatchers.Main) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }
}
```

### ✅ Error #3 (CRITICAL): Первые GPS-точки терялись

**Проблема:**
- `locationTracker.requestLocationUpdates()` вызывался ДО подписки на `trackPointFlow`
- `SharedFlow` с `replay=1` терял первые эмиссии

**Исправление в `WalkTrackingService.kt`:**
1. Сначала создаётся `trackingJob` с подпиской на `trackPointFlow`
2. Затем вызывается `locationTracker.requestLocationUpdates()`

**Код:**
```kotlin
private fun startTracking() {
    createNotificationChannel()
    val notification = buildNotification()
    startForeground(NOTIFICATION_ID, notification)

    // ⚠️ Сначала подписываемся на trackPointFlow, потом запрашиваем обновления
    trackingJob = serviceScope.launch {
        locationTracker.trackPointFlow.collect { trackPoint ->
            val speedMs = trackPoint.speed.toDouble()
            if (speedMs > maxSpeedMps) maxSpeedMps = speedMs
            repository.saveTrackPoint(trackPoint.copy(walkId = currentWalkId))
        }
    }

    // Теперь, когда коллектор подписан, запрашиваем GPS-обновления
    locationTracker.requestLocationUpdates()
}
```

### ✅ Error #5 (MEDIUM): maxSpeedMps всегда 0

**Проблема:**
- `Location.getSpeed()` для NETWORK_PROVIDER часто возвращает 0.0
- `maxSpeedMps` всегда оставался 0

**Исправление в `LocationTracker.kt`:**
1. Добавлен метод `calculateSpeedFromLastPoint()`
2. Если `location.speed <= 0`, скорость вычисляется через `haversineDistance(prev, curr) / timeDelta`
3. Рассчитанная скорость используется при создании `TrackPoint`

**Код:**
```kotlin
private fun calculateSpeedFromLastPoint(location: Location): Float {
    val lastTp = lastTrackPoint ?: return location.speed
    
    if (location.speed > 0f) {
        return location.speed
    }
    
    val timeDeltaSeconds = (location.time - lastTp.timestamp.time) / 1000.0
    if (timeDeltaSeconds <= 0) return 0f
    
    val distance = haversineDistance(
        lastTp.latitude, lastTp.longitude,
        location.latitude, location.longitude
    )
    
    return (distance / timeDeltaSeconds).toFloat()
}
```

### ✅ Duplicate Track Point Saves

**Проблема:**
- MainViewModel вызывал `repository.saveTrackPoint()` в `subscribeToLocationUpdates()`
- WalkTrackingService тоже вызывал `repository.saveTrackPoint()` в `trackPointFlow.collect()`
- Каждая точка сохранялась ДВАЖДЫ

**Исправление в `MainViewModel.kt`:**
1. Убран `repository.saveTrackPoint(currentPoint)` из `subscribeToLocationUpdates()`
2. MainViewModel теперь ТОЛЬКО обновляет UI (distance, speed, duration)
3. WalkTrackingService отвечает за сохранение точек в БД

**Комментарий в коде:**
```kotlin
// ⚠️ НЕ сохраняем точку в БД здесь — это делает WalkTrackingService
// repository.saveTrackPoint(currentPoint) // УДАЛЕНО: дублирование
```

## Итоговые изменения

### Файлы изменены:
1. `app/src/main/java/com/pandakind/steptrail/service/WalkTrackingService.kt`
   - Исправлен порядок подписки на GPS
   - Исправлена остановка сервиса
   - Добавлена обработка ошибок

2. `app/src/main/java/com/pandakind/steptrail/data/location/LocationTracker.kt`
   - Добавлен расчёт скорости из расстояния
   - Исправлена проблема с 0 скоростью для NETWORK_PROVIDER

3. `app/src/main/java/com/pandakind/steptrail/ui/main/MainViewModel.kt`
   - Убрано дублирование сохранения точек
   - MainViewModel только обновляет UI

### Верификация:
- [x] Сборка `./gradlew :app:assembleDebug` проходит ✅
- [x] Все тесты `./gradlew :app:testDebugUnitTest` проходят ✅
- [ ] Ручное тестирование на устройстве/эмуляторе (требуется проверка)

## Следующие шаги для ручного тестирования

1. Запустить приложение на устройстве/эмуляторе
2. Нажать "Начать отслеживание"
3. Проверить:
   - [ ] GPS статус меняется на "Активен"
   - [ ] Дистанция увеличивается при ходьбе
   - [ ] Скорость отображается корректно (не 0 при движении)
   - [ ] Таймер идёт
4. Остановить отслеживание
5. Проверить:
   - [ ] Прогулка корректно сохранена в журнале
   - [ ] Дистанция и длительность совпадают
   - [ ] Нет дублирования точек в БД
6. Запустить новую прогулку — убедиться, что старая корректно завершена
