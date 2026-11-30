package com.soundsleeper.app.platform

import androidx.compose.runtime.Composable
import com.soundsleeper.app.enum_.PermissionType
import com.soundsleeper.app.ui.onboarding.PermissionContract

/** 측정에 필요한 권한(마이크·알림·배터리 최적화 제외·정확한 알람·전체 화면 알림)을 확인하고 요청하는 창구. */
interface PermissionHandler {
    /** 지금 각 권한이 허용됐는지 읽는다(설정 화면에서 바꾸고 돌아왔을 수 있으므로 매번 새로 읽는다). */
    fun checkPermissionState(): PermissionContract.State
    /** 권한 하나를 요청한다. 시스템 대화상자가 없는 권한(배터리 최적화·정확한 알람·전체 화면 알림)은 해당 설정 화면으로 보낸다. */
    fun request(type: PermissionType)

    /**
     * 측정에 필요한 런타임 권한을 시스템 대화상자 한 번으로 모두 요청한다.
     *
     * 권한마다 따로 요청하면 대화상자가 연달아 뜨고, 그 사이를 앱이 만든 안내 화면이 메워야
     * 했다. 배터리 최적화 제외는 시스템 대화상자가 없어 여기 포함되지 않는다.
     */
    fun requestTrackingPermissions()
}
/** 화면 수명에 묶인 [PermissionHandler]를 만든다. 요청 결과는 [onResult]로 받는다. */
@Composable
expect fun rememberPermissionHandler(
    onResult: (PermissionType, Boolean) -> Unit
): PermissionHandler

expect val isAndroidPlatform: Boolean