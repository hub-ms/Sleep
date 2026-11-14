package com.soundsleeper.app.platform

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.soundsleeper.app.enum_.PermissionType
import androidx.core.net.toUri
import com.soundsleeper.app.ui.onboarding.PermissionContract

class AndroidPermissionHandler(
    private val context: Context,
    private val onLaunchAudio: () -> Unit,
    private val onLaunchNotification: () -> Unit,
    private val onLaunchBatteryOptimization: () -> Unit,
    private val onLaunchTrackingPermissions: () -> Unit,
    private val onLaunchExactAlarm: () -> Unit,
    private val onLaunchFullScreenIntent: () -> Unit,
) : PermissionHandler {
    override fun checkPermissionState(): PermissionContract.State {
        fun isGranted(permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        val pm = context.getSystemService(PowerManager::class.java)
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        return PermissionContract.State(
            audio = isGranted(Manifest.permission.RECORD_AUDIO),
            notification = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isGranted(Manifest.permission.POST_NOTIFICATIONS),
            batteryOptimizationIgnored = pm.isIgnoringBatteryOptimizations(context.packageName),
            exactAlarmGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms(),
            fullScreenIntentGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                notificationManager.canUseFullScreenIntent(),
        )
    }

    override fun requestTrackingPermissions() = onLaunchTrackingPermissions()

    override fun request(type: PermissionType) {
        Log.d("PermissionCheck", "Requesting permission: $type")
        when (type) {
            PermissionType.AUDIO -> onLaunchAudio()
            PermissionType.NOTIFICATION -> onLaunchNotification()
            PermissionType.BATTERY_OPTIMIZATION -> onLaunchBatteryOptimization()
            PermissionType.EXACT_ALARM -> onLaunchExactAlarm()
            PermissionType.FULL_SCREEN_INTENT -> onLaunchFullScreenIntent()
        }
    }
}

@Composable
actual fun rememberPermissionHandler(
    onResult: (PermissionType, Boolean) -> Unit
): PermissionHandler {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)

    val trackingPermissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        result.forEach { (permission, granted) ->
            when (permission) {
                Manifest.permission.RECORD_AUDIO -> currentOnResult(PermissionType.AUDIO, granted)
                Manifest.permission.POST_NOTIFICATIONS ->
                    currentOnResult(PermissionType.NOTIFICATION, granted)
            }
        }
    }

    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { currentOnResult(PermissionType.AUDIO, it) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { currentOnResult(PermissionType.NOTIFICATION, it) }

    // 배터리 설정 화면에서 돌아왔을 때 상태 확인 및 결과를 콜백하는 단일 런처
    val batteryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val pm = context.getSystemService(PowerManager::class.java)
        currentOnResult(
            PermissionType.BATTERY_OPTIMIZATION,
            pm.isIgnoringBatteryOptimizations(context.packageName)
        )
    }

    // 정확한 알람 설정 화면에서 돌아왔을 때 상태를 다시 확인하는 런처(Android 12+).
    val exactAlarmLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        currentOnResult(PermissionType.EXACT_ALARM, granted)
    }

    // 전체화면 알림 설정 화면에서 돌아왔을 때 상태를 다시 확인하는 런처(Android 14+).
    val fullScreenIntentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        currentOnResult(PermissionType.FULL_SCREEN_INTENT, granted)
    }

    return remember(
        context,
        audioLauncher,
        notificationLauncher,
        batteryLauncher,
        trackingPermissionsLauncher,
        exactAlarmLauncher,
        fullScreenIntentLauncher,
    ) {
        AndroidPermissionHandler(
            context = context,
            onLaunchTrackingPermissions = {
                val permissions = buildList {
                    add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        currentOnResult(PermissionType.NOTIFICATION, true)
                    }
                }
                trackingPermissionsLauncher.launch(permissions.toTypedArray())
            },
            onLaunchAudio = { audioLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            onLaunchNotification = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    currentOnResult(PermissionType.NOTIFICATION, true)
                }
            },
            onLaunchBatteryOptimization = {
                val pm = context.getSystemService(PowerManager::class.java)
                if (pm.isIgnoringBatteryOptimizations(context.packageName)) {
                    currentOnResult(PermissionType.BATTERY_OPTIMIZATION, true)
                    return@AndroidPermissionHandler
                }

                // 정책 위반 소지가 있는 ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS를 제거하고
                // 안전한 Fallback 설정 화면으로 바로 이동시킵니다.
                openBatteryOptimizationSettingsFallback(context, batteryLauncher)
            },
            onLaunchExactAlarm = {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    currentOnResult(PermissionType.EXACT_ALARM, true)
                    return@AndroidPermissionHandler
                }
                exactAlarmLauncher.launch(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = "package:${context.packageName}".toUri()
                    }
                )
            },
            onLaunchFullScreenIntent = {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    currentOnResult(PermissionType.FULL_SCREEN_INTENT, true)
                    return@AndroidPermissionHandler
                }
                fullScreenIntentLauncher.launch(
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = "package:${context.packageName}".toUri()
                    }
                )
            },
        )
    }
}

actual val isAndroidPlatform: Boolean = true

private fun openBatteryOptimizationSettingsFallback(
    context: Context,
    launcher: androidx.activity.result.ActivityResultLauncher<Intent>
) {
    // 1순위: 삼성 스마트 매니저 배터리 설정 화면
    val samsungIntent = Intent().apply {
        component = ComponentName(
            "com.samsung.android.lool",
            "com.samsung.android.sm.ui.battery.BatteryActivity"
        )
    }

    // 2순위: 가장 안전하고 구글이 권장하는 앱 상세 설정 화면
    val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
    }

    runCatching {
        launcher.launch(samsungIntent)
    }.onFailure {
        launcher.launch(appDetailsIntent)
    }
}
