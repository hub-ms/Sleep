package com.somniwave.app.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.app.AlarmManager
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.somniwave.app.enum_.PermissionType
import com.somniwave.app.ui.onboarding.PermissionContract
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

/** Activity Result 런처를 묶어 둔 [PermissionHandler]. 런처는 [rememberPermissionHandler]가 화면 수명에 맞춰 만든다. */
class AndroidPermissionHandler(
    private val context: Context,
    private val onLaunchAudio: () -> Unit,
    private val onLaunchNotification: () -> Unit,
    private val onOpenAppSettings: () -> Unit,
    private val onOpenNotificationSettings: () -> Unit,
    private val onOpenExactAlarmSettings: () -> Unit,
) : PermissionHandler {
    override fun checkPermissionState(): PermissionContract.State {
        /** 런타임 권한 하나가 허용됐는지. */
        fun isGranted(permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        return PermissionContract.State(
            audio = isGranted(Manifest.permission.RECORD_AUDIO),
            notification = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isGranted(Manifest.permission.POST_NOTIFICATIONS),
        ).also(::logIfChanged)
    }

    override fun isExactAlarmAllowed(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    override fun openAppSettings() = onOpenAppSettings()
    override fun openNotificationSettings() = onOpenNotificationSettings()
    override fun openExactAlarmSettings() = onOpenExactAlarmSettings()

    override fun request(type: PermissionType) {
        Log.d("PermissionCheck", "Requesting permission: $type")
        QaLog.log(QaEvent.PERM_RESULT, "step" to "request", "type" to type)
        when (type) {
            PermissionType.AUDIO -> onLaunchAudio()
            PermissionType.NOTIFICATION -> onLaunchNotification()
            PermissionType.EXACT_ALARM -> onOpenExactAlarmSettings()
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

    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { currentOnResult(PermissionType.AUDIO, it) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { currentOnResult(PermissionType.NOTIFICATION, it) }

    return remember(
        context,
        audioLauncher,
        notificationLauncher,
    ) {
        AndroidPermissionHandler(
            context = context,
            onLaunchAudio = { audioLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            onOpenAppSettings = {
                // 마이크를 두 번 이상 거부한 사용자는 앱 정보 첫 화면이 아니라 권한 목록으로 바로 안내한다.
                // 일부 제조사 UI는 ACTION_MANAGE_APP_PERMISSIONS 를 지원하지 않아 앱 정보 화면으로 대체한다.
                val permissionIntent = Intent("android.intent.action.MANAGE_APP_PERMISSIONS").apply {
                    putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val target = if (permissionIntent.resolveActivity(context.packageManager) != null) {
                    permissionIntent
                } else fallbackIntent
                try {
                    context.startActivity(target)
                } catch (_: Exception) {
                    context.startActivity(fallbackIntent)
                }
            },
            onOpenNotificationSettings = {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(
                        Settings.EXTRA_APP_PACKAGE, context.packageName
                    )
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            },
            onOpenExactAlarmSettings = {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            },
            onLaunchNotification = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    currentOnResult(PermissionType.NOTIFICATION, true)
                }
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
    )
}
