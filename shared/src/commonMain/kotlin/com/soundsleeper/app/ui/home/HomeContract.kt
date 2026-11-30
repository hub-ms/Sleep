package com.soundsleeper.app.ui.home

/** 홈 화면 하단 탭. 순서가 곧 탭 바의 표시 순서다. */
enum class HomeTab {
    HOME, MUSIC, REPORT, MYPAGE;
}

/** 홈 화면(하단 탭 컨테이너)의 MVI 계약. 각 탭의 내용은 탭별 ViewModel이 따로 관리한다. */
object HomeContract {
    /** @property selectedTab 지금 보고 있는 하단 탭 */
    data class State(
        val selectedTab: HomeTab = HomeTab.HOME,
    )

    /** 홈 컨테이너의 사용자 동작. */
    sealed class Intent {
        /** 하단 탭 전환. 측정 종료 후 리포트 탭으로, 위젯 빠른 시작 시 홈 탭으로 자동 전환할 때도 쓴다. */
        data class SelectBottomTab(val tab: HomeTab) : Intent()
    }
}
