package com.somniwave.app.ui.onboarding

/** 측정 권한 상태 계약. */
object PermissionContract {
    /** 권한별 허용 여부. */
    data class State(
        val audio: Boolean = false,
        val notification: Boolean = false,
    ) {
        /** 측정을 시작하는 데 필요한 권한. */
        fun isAllGranted(): Boolean = audio

        /** 알림 권한은 선택 사항이며 측정 진입을 막지 않는다. */
        fun canStartMeasurement(): Boolean = audio
    }
}
