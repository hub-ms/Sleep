package com.soundsleeper.app.ui.onboarding

import com.soundsleeper.app.ui.common.AppScopedScreenModel
import com.soundsleeper.app.enum_.PermissionType
import io.github.aakira.napier.Napier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 측정에 필요한 권한 상태를 들고 있는 ViewModel. 권한 요청 결과로 갱신된다. */
class PermissionViewModel : AppScopedScreenModel() {

    private val _state = MutableStateFlow(PermissionContract.State())
    val state: StateFlow<PermissionContract.State> = _state.asStateFlow()

    /** 권한 하나의 허용 여부를 반영한다. */
    fun updatePermission(type: PermissionType, granted: Boolean) {
        Napier.d(tag = "OnboardingVM", message = "Update permission: $type = $granted")
        _state.update {
            when (type) {
                PermissionType.AUDIO -> it.copy(audio = granted)
                PermissionType.NOTIFICATION -> it.copy(notification = granted)
                PermissionType.BATTERY_OPTIMIZATION -> it.copy(batteryOptimizationIgnored = granted)
                PermissionType.EXACT_ALARM -> it.copy(exactAlarmGranted = granted)
                PermissionType.FULL_SCREEN_INTENT -> it.copy(fullScreenIntentGranted = granted)
            }
        }
    }
}
