package com.soundsleeper.app.ui.home

import kotlinx.datetime.LocalDateTime

enum class HomeTab {
    HOME, MUSIC, REPORT, MYPAGE;
}

object HomeContract {
    data class State(
        val selectedTab: HomeTab = HomeTab.HOME,
        val isTimer: Boolean = false,
        val timerMinutes: Int? = null,
        val musicName: String? = null,
        val wakeUpTime: LocalDateTime? = null,
        val isRestoring: Boolean = false,
    )
    sealed class Intent {
        object SleepSettingClicked : Intent()
        object SleepMusicClicked : Intent()

        /** 하단 탭 전환. 측정 종료 후 리포트 탭으로 자동 전환할 때도 이 Intent가 쓰인다. */
        data class SelectBottomTab(val tab: HomeTab) : Intent()

        object ToggleTimer: Intent()
        data class SetTimerMinutes(val minutes: Int): Intent()
    }
    sealed class Effect {
        object NavigateToSleepSetting : Effect()
        data class NavigateToReport(val sessionId: String) : Effect()

        object NavigateToSleepMusicSelection : Effect()
    }
}
