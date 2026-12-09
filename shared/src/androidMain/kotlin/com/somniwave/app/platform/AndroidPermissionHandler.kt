package com.somniwave.app.platform

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.core.net.toUri
import com.somniwave.app.enum_.PermissionType
import com.somniwave.app.ui.onboarding.PermissionContract
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

/** Activity Result 런처를 묶어 둔 [PermissionHandler]. 런처는 [rememberPermissionHandler]가 화면 수명에 맞춰 만든다. */
class AndroidPermissionHandler(
    private val context: Context,
    private val onLaunchAudio: () -> Unit,
    private val onLaunchNotification: () -> Unit,
    private val onLaunchTrackingPermissions: () -> Unit,
    private val onLaunchExactAlarm: () -> Unit,
) : PermissionHandler {
    override fun checkPermissionState(): PermissionContract.State {
        /** 런타임 권한 하나가 허용됐는지. */
        fun isGranted(permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        return PermissionContract.State(
            audio = isGranted(Manifest.permission.RECORD_AUDIO),
            notification = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isGranted(Manifest.permission.POST_NOTIFICATIONS),
            exactAlarmGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms(),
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
            PermissionType.EXACT_ALARM -> onLaunchExactAlarm()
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

    // 정확한 알람 설정 화면에서 돌아왔을 때 상태를 다시 확인하는 런처(Android 12+).
    val exactAlarmLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        currentOnResult(PermissionType.EXACT_ALARM, granted)
    }

    return remember(
        context,
        audioLauncher,
        notificationLauncher,
        trackingPermissionsLauncher,
        exactAlarmLauncher,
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
        )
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
        "exactAlarm" to state.exactAlarmGranted,
    )
}
