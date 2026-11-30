package com.soundsleeper.app.ui.home

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @Test
    fun `처음에는 홈 탭이 선택돼 있다`() = runTest {
        val vm = HomeViewModel(scope = backgroundScope)

        assertEquals(HomeTab.HOME, vm.state.value.selectedTab)
    }

    @Test
    fun `탭 선택 인텐트는 보낸 순서대로 반영돼 마지막 탭이 남는다`() = runTest {
        val vm = HomeViewModel(scope = backgroundScope)

        vm.sendIntent(HomeContract.Intent.SelectBottomTab(HomeTab.REPORT))
        vm.sendIntent(HomeContract.Intent.SelectBottomTab(HomeTab.MYPAGE))
        runCurrent()

        assertEquals(HomeTab.MYPAGE, vm.state.value.selectedTab)
    }
}
