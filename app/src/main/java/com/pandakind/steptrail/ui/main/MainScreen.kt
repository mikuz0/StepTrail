package com.pandakind.steptrail.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Build.VERSION
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandakind.steptrail.R
import com.pandakind.steptrail.ui.theme.*

/**
 * Главный экран приложения.
 * Отображает статистику прогулки и кнопку Старт/Стоп.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    onNavigateToJournal: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Launcher для запроса разрешений
    var permissionRequested by remember { mutableStateOf(false) }
    
    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        permissionRequested = true
        val hasFineLocation = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        viewModel.onPermissionsChecked(hasFineLocation)
    }

    // Динамически проверяем разрешения при каждом перерисовке
    var hasPermission by remember { mutableStateOf(
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    ) }

    // Обновляем hasPermission при каждом перерисовке
    LaunchedEffect(context) {
        hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionsChecked(hasPermission)
    }

    LaunchedEffect(hasPermission, permissionRequested) {
        if (!hasPermission && !permissionRequested) {
            permissionRequested = true
            permissionsLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else if (hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !permissionRequested) {
            permissionRequested = true
            val backgroundStatus = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            )
            if (backgroundStatus != PackageManager.PERMISSION_GRANTED &&
                backgroundStatus != PackageManager.PERMISSION_DENIED) {
                permissionsLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.app_name),
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = onNavigateToJournal) {
                        Icon(
                            Icons.Default.List,
                            contentDescription = stringResource(R.string.journal_distance)
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Индикатор статуса GPS
            GpsStatusIndicator(status = uiState.gpsStatus)

            // Детальная информация о GPS (точность, возраст, провайдер, mock)
            if (uiState.isTracking || uiState.gpsStatus != GpsStatus.NO_PERMISSION) {
                GpsDetailInfo(uiState = uiState)
            }

            // Кнопка Старт/Стоп
            TrackingButton(
                isTracking = uiState.isTracking,
                onClick = viewModel::toggleTracking
            )

            // Статистика
            StatisticsGrid(uiState = uiState)

            // Счётчики точек (во время и после прогулки)
            if (uiState.isTracking || uiState.totalPoints > 0) {
                PointCounters(total = uiState.totalPoints, used = uiState.usedPoints, filtered = uiState.filteredPoints)
            }
        }
    }
}

/**
 * Индикатор статуса GPS.
 */
@Composable
private fun GpsStatusIndicator(status: GpsStatus) {
    val info = when (status) {
        GpsStatus.NO_PERMISSION -> Triple(
            stringResource(R.string.gps_no_permission),
            Red,
            Icons.Default.Close
        )
        GpsStatus.GPS_OFF -> Triple(
            stringResource(R.string.gps_gps_off),
            Gray,
            Icons.Default.Warning
        )
        GpsStatus.SEARCHING -> Triple(
            stringResource(R.string.gps_searching),
            Orange,
            Icons.Default.Refresh
        )
        GpsStatus.WEAK_SIGNAL -> Triple(
            stringResource(R.string.gps_weak_signal),
            Yellow,
            Icons.Default.LocationOn
        )
        GpsStatus.ACTIVE -> Triple(
            stringResource(R.string.gps_active),
            Green,
            Icons.Default.LocationOn
        )
        GpsStatus.STALE -> Triple(
            stringResource(R.string.gps_stale, 0),
            Red,
            Icons.Default.Warning
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = info.second.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = info.third,
                contentDescription = null,
                tint = info.second,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = info.first,
                color = info.second,
                fontSize = 14.sp
            )
        }
    }
}

/**
 * Детальная информация о GPS: точность, возраст, провайдер, mock.
 */
@Composable
private fun GpsDetailInfo(uiState: MainUiState) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Точность
        uiState.accuracyMeters?.let { acc ->
            Text(
                text = stringResource(R.string.gps_accuracy, acc.toInt()),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }

        // Возраст фикса
        if (uiState.lastFixAgeSeconds > 0) {
            Text(
                text = stringResource(R.string.gps_fix_age, uiState.lastFixAgeSeconds),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }

        // Провайдер
        uiState.provider?.takeIf { it.isNotEmpty() }?.let { provider ->
            Text(
                text = stringResource(R.string.gps_provider, provider),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }

        // Предупреждение о mock
        if (uiState.isMockLocation) {
            Text(
                text = stringResource(R.string.gps_mock_warning),
                fontSize = 12.sp,
                color = Orange,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Счётчики точек трека.
 */
@Composable
private fun PointCounters(total: Int, used: Int, filtered: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
    ) {
        Text(
            text = stringResource(R.string.gps_point_counters, total, used, filtered),
            modifier = Modifier.padding(8.dp),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

/**
 * Большая кнопка Старт/Стоп.
 */
@Composable
private fun TrackingButton(isTracking: Boolean, onClick: () -> Unit) {
    val (text, bgColor) = if (isTracking) {
        stringResource(R.string.btn_stop) to Red
    } else {
        stringResource(R.string.btn_start) to Green
    }

    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bgColor)
    ) {
        Text(
            text = text,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

/**
 * Сетка статистики.
 */
@Composable
private fun StatisticsGrid(uiState: MainUiState) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatRow(
            label = stringResource(R.string.speed_current),
            value = "%.1f".format(uiState.currentSpeedKmh),
            unit = stringResource(R.string.kmh)
        )
        StatRow(
            label = stringResource(R.string.speed_avg),
            value = "%.1f".format(uiState.avgSpeedKmh),
            unit = stringResource(R.string.kmh)
        )
        StatRow(
            label = stringResource(R.string.distance),
            value = "%.2f".format(uiState.distanceKm),
            unit = stringResource(R.string.km)
        )
        StatRow(
            label = stringResource(R.string.duration),
            value = formatDuration(uiState.durationSeconds),
            unit = ""
        )
    }
}

/**
 * Строка статистики.
 */
@Composable
private fun StatRow(label: String, value: String, unit: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                fontSize = 14.sp
            )
            Text(
                text = "$value $unit",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }
    }
}

/**
 * Форматирует длительность в секундах в строку чч:мм:сс.
 */
fun formatDuration(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hours > 0) {
        "%02d:%02d:%02d".format(hours, minutes, secs)
    } else {
        "%02d:%02d".format(minutes, secs)
    }
}
