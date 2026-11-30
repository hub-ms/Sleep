package com.soundsleeper.app.ui.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 홈 화면 위젯의 "수면 시작" 버튼으로 앱이 열렸다는 신호를 홈 화면까지 전달하는 단일 통로.
 *
 * 위젯 → MainActivity(인텐트 extra) → 스플래시/로그인 판정 → HomeScreen 순서로 화면이 바뀌는 동안
 * 요청이 사라지지 않도록, 소비될 때까지 값을 들고 있는 StateFlow로 둔다.
 * HomeScreen은 [pending]이 true가 되면 [consume]으로 비운 뒤 "수면 시작" 버튼과 똑같은 경로
 * (권한 확인 → 측정 시작)를 탄다.
 */
object QuickStartRequest {
    /** 위젯의 "수면 시작" 버튼이 런처 인텐트에 붙이는 boolean extra 키. MainActivity가 읽는다. */
    const val EXTRA_QUICK_START_SLEEP = "QUICK_START_SLEEP"

    private val _pending = MutableStateFlow(false)

    /** 아직 처리되지 않은 빠른 시작 요청이 있는지. */
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    /** 위젯으로 앱이 열렸을 때 호출한다. 이미 요청이 있으면 그대로 유지된다(중복 시작 방지). */
    fun request() {
        _pending.value = true
    }

    /**
     * 요청을 꺼내며 비운다.
     * @return 처리할 요청이 있었으면 true. 동시에 두 곳에서 불러도 한 곳만 true를 받는다.
     */
    fun consume(): Boolean = _pending.compareAndSet(expect = true, update = false)
}
