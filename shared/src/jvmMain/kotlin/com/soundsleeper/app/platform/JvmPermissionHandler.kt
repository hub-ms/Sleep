package com.soundsleeper.app.platform

import androidx.compose.runtime.Composable
import com.soundsleeper.app.enum_.PermissionType
import com.soundsleeper.app.ui.onboarding.PermissionContract

/** JVM용 [PermissionHandler]. 권한 상태는 기본값(State())을 돌려주고 요청은 무시한다. */
class JvmPermissionHandler: PermissionHandler {
    override fun checkPermissionState(): PermissionContract.State = PermissionContract.State()
    override fun request(type: PermissionType) {}
    override fun requestTrackingPermissions() {}
}

/** JVM에서는 늘 [JvmPermissionHandler]를 돌려준다. */
@Composable
actual fun rememberPermissionHandler(
    onResult: (PermissionType, Boolean) -> Unit
): PermissionHandler = JvmPermissionHandler()

actual val isAndroidPlatform: Boolean = true
