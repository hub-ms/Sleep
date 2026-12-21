package com.somniwave.app.platform

import androidx.compose.runtime.Composable
import com.somniwave.app.enum_.PermissionType
import com.somniwave.app.ui.onboarding.PermissionContract

/** 측정에 필요한 권한(마이크·알림·배터리 최적화 제외·정확한 알람·전체 화면 알림)을 확인하고 요청하는 창구. */
interface PermissionHandler {
    /** 지금 각 권한이 허용됐는지 읽는다(설정 화면에서 바꾸고 돌아왔을 수 있으므로 매번 새로 읽는다). */
    fun checkPermissionState(): PermissionContract.State
    /** 권한 하나를 요청한다. 시스템 대화상자가 없는 권한(배터리 최적화·정확한 알람·전체 화면 알림)은 해당 설정 화면으로 보낸다. */
    fun request(type: PermissionType)

    /** Android 앱 권한 상세 설정으로 이동한다(마이크 등 필수 권한이 반복 거부된 경우). */
    fun openAppSettings()

    /** 앱 알림 권한 설정으로 바로 이동한다. */
    fun openNotificationSettings()

    /** Android 12+의 알람 및 리마인더(정확한 알람) 설정으로 이동한다. */
    fun openExactAlarmSettings()

    /** 정확한 알람 권한이 현재 허용되어 있는지 확인한다. */
    fun isExactAlarmAllowed(): Boolean
}
/** 화면 수명에 묶인 [PermissionHandler]를 만든다. 요청 결과는 [onResult]로 받는다. */
@Composable
expect fun rememberPermissionHandler(
    onResult: (PermissionType, Boolean) -> Unit
): PermissionHandler
