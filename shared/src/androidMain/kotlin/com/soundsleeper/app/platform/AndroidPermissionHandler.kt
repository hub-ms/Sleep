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
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

/** Activity Result 런처를 묶어 둔 [PermissionHandler]. 런처는 [rememberPermissionHandler]가 화면 수명에 맞춰 만든다. */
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
        /** 런타임 권한 하나가 허용됐는지. */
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
        ).also(::logIfChanged)
    }

    override fun requestTrackingPermissions() {
        QaLog.log(QaEvent.PERM_RESULT, "step" to "request", "type" to "TRACKING(AUDIO+NOTIFICATION)")
        onLaunchTrackingPermissions()
    }

    override fun request(type: PermissionType) {
        Log.d("PermissionCheck", "Requesting permission: $type")
        QaLog.log(QaEvent.PERM_RESULT, "step" to "request", "type" to type)
        when (type) {
            PermissionType.AUDIO -> onLaunchAudio()
            PermissionType.NOTIFICATION -> onLaunchNotification()
            PermissionType.BATTERY_OPTIMIZATION -> onLaunchBatteryOptimization()
            PermissionType.EXACT_ALARM -> onLaunchExactAlarm()
            PermissionType.FULL_SCREEN_INTENT -> onLaunchFullScreenIntent()
        }
    }
}

/** 권한 요청 런처들과 설정 화면 이동 런처를 등록하고, 결과를 [onResult]로 돌려주는 핸들러를 만든다. */
@Composable
actual fun rememberPermissionHandler(
    onResult: (PermissionType, Boolean) -> Unit
): PermissionHandler {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState<(PermissionType, Boolean) -> Unit> { type, granted ->
        QaLog.log(QaEvent.PERM_RESULT, "step" to "result", "type" to type, "granted" to granted)
        onResult(type, granted)
    }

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

                // 앱 전용 "배터리 사용 제한 없음" 시스템 허용 팝업을 바로 띄운다. 삼성은 라디오
                // (제한 없음/최적화/제한) 화면을 외부에서 직접 열 수 없어, 설정 화면으로 보내면 목록에서
                // 앱을 한 번 더 찾아 눌러야 했다. 팝업을 못 여는 기기에서만 설정 화면 폴백으로 간다.
                val requested = runCatching {
                    batteryLauncher.launch(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                            .setData("package:${context.packageName}".toUri())
                    )
                }.isSuccess
                if (!requested) openBatteryOptimizationSettingsFallback(context, batteryLauncher)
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

/**
 * "제한 없음 / 최적화 / 제한" 라디오 버튼이 있는 **앱별 배터리 사용 화면**으로 바로 보낸다.
 * 그 화면이 없는 기기에서만 배터리 최적화 목록 → 앱 정보 순으로 물러난다.
 *
 * 예전 1순위였던 삼성 디바이스 케어(com.samsung.android.lool) 화면은 앱별 설정이 아니라 기기 전체
 * 배터리 화면이라 사용자가 앱을 다시 찾아 들어가야 했다. 그래서 뺐다.
 * 1순위는 호출부의 ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS 시스템 팝업이고, 이 함수는 그 팝업을
 * 열 수 없을 때만 쓰는 폴백이다.
 */
private fun openBatteryOptimizationSettingsFallback(
    context: Context,
    launcher: androidx.activity.result.ActivityResultLauncher<Intent>
) {
    val packageUri = "package:${context.packageName}".toUri()
    val candidates = buildList {
        // 삼성(One UI 6+)은 VIEW_ADVANCED_POWER_USAGE_DETAIL 이 AOSP 의 "백그라운드 사용 허용" 토글 화면으로
        // 열리고, "제한 없음/최적화/제한" 라디오 화면은 "앱 배터리 사용량" 목록에서 앱을 눌러야 나온다.
        // 이 목록은 package 데이터를 주면 우리 앱 줄로 스크롤해 강조해 준다(2026-11-30 SM-S921N 실측).
        if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            add(
                Intent().setComponent(
                    ComponentName("com.android.settings", "com.android.settings.Settings\$AppBatteryUsageActivity")
                ).setData(packageUri)
            )
        }
        // AOSP·픽셀: 설정 > 앱 > 배터리 의 앱별 상세(AdvancedPowerUsageDetail).
        add(Intent("android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL").setData(packageUri))
        // API 31+ 공개 액션. 기기에 따라 위와 같은 화면으로 열린다.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Intent("android.settings.APP_BATTERY_SETTINGS").setData(packageUri))
        }
        // 앱별 화면이 없으면 배터리 최적화 앱 목록.
        add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        // 최후: 앱 정보.
        add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(packageUri))
    }
    for (intent in candidates) {
        // 처리할 화면이 없으면 launch 가 ActivityNotFoundException 을 던진다 → 다음 후보로.
        // (resolveActivity 는 Android 11+ 패키지 가시성 때문에 설정 앱도 못 찾을 수 있어 쓰지 않는다.)
        if (runCatching { launcher.launch(intent) }.isSuccess) return
    }
}

/** 권한 상태가 바뀌었을 때만 PERM_RESULT(step=state)를 남긴다. 설정에서 권한을 끄고 돌아온 경우(PERM01) 판정용. */
private var lastQaPermissionState: PermissionContract.State? = null

private fun logIfChanged(state: PermissionContract.State) {
    if (!QaLog.isEnabled || state == lastQaPermissionState) return
    lastQaPermissionState = state
    QaLog.log(
        QaEvent.PERM_RESULT, "step" to "state",
        "audio" to state.audio, "notification" to state.notification,
        "batteryOptIgnored" to state.batteryOptimizationIgnored,
        "exactAlarm" to state.exactAlarmGranted, "fullScreenIntent" to state.fullScreenIntentGranted,
    )
}
