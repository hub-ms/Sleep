package com.somniwave.app.platform

import androidx.compose.runtime.Composable
import com.somniwave.app.enum_.PermissionType
import com.somniwave.app.ui.onboarding.PermissionContract

/** JVM용 [PermissionHandler]. 권한 상태는 기본값(State())을 돌려주고 요청은 무시한다. */
class JvmPermissionHandler: PermissionHandler {
    override fun checkPermissionState(): PermissionContract.State = PermissionContract.State()
    override fun request(type: PermissionType) {}
    override fun openAppSettings() {}
    override fun openNotificationSettings() {}
    override fun openExactAlarmSettings() {}
    override fun isExactAlarmAllowed(): Boolean = true
}

/** JVM에서는 늘 [JvmPermissionHandler]를 돌려준다. */
@Composable
actual fun rememberPermissionHandler(
    onResult: (PermissionType, Boolean) -> Unit
): PermissionHandler = JvmPermissionHandler()
