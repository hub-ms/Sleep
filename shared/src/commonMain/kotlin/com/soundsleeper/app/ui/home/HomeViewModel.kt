package com.soundsleeper.app.ui.home

import com.soundsleeper.app.ui.common.AppScopedScreenModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

/**
 * 홈 화면의 하단 탭 선택 상태를 들고 있는 ViewModel.
 *
 * 앱 전역 싱글톤(Koin single)이라, 리포트 화면 등 다른 화면에 갔다 돌아와도 마지막 탭이 유지된다.
 * 탭 안의 내용(음악·리포트·설정 등)은 각 탭의 ViewModel이 담당한다.
 *
 * @param scope 테스트에서 runTest의 backgroundScope를 넘기기 위한 선택 인자(기본은 Main 디스패처)
 */
class HomeViewModel(scope: CoroutineScope? = null) : AppScopedScreenModel(scope) {
    private val _state = MutableStateFlow(HomeContract.State())

    /** 화면이 구독하는 현재 상태. */
    val state: StateFlow<HomeContract.State> = _state.asStateFlow()

    private val _intentChannel = Channel<HomeContract.Intent>(Channel.BUFFERED)

    init {
        // 인텐트는 보낸 순서대로 하나씩 처리한다(탭을 빠르게 연달아 눌러도 마지막 선택이 남는다).
        modelScope.launch {
            _intentChannel.receiveAsFlow().collect { intent -> processIntent(intent) }
        }
    }

    /** 화면에서 사용자 동작을 전달한다. */
    fun sendIntent(intent: HomeContract.Intent) {
        modelScope.launch { _intentChannel.send(intent) }
    }

    /** 인텐트 하나를 처리한다. */
    private fun processIntent(intent: HomeContract.Intent) {
        when (intent) {
            is HomeContract.Intent.SelectBottomTab -> {
                QaLog.log(QaEvent.SCREEN, "name" to "tab", "tab" to intent.tab)
                _state.update { it.copy(selectedTab = intent.tab) }
            }
        }
    }
}
