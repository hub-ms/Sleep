package com.somniwave.app.ui.onboarding

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TapCounterTest {

    @Test
    fun `짧은 시간 안에 3번 탭하면 한 번 동작하고 다시 처음부터 센다`() {
        val counter = TapCounter()
        assertFalse(counter.onTap(0))
        assertFalse(counter.onTap(300))
        assertTrue(counter.onTap(600))
        assertFalse(counter.onTap(700))
    }

    @Test
    fun `탭 사이가 벌어지면 처음부터 다시 센다`() {
        val counter = TapCounter(windowMillis = 1_500)
        assertFalse(counter.onTap(0))
        assertFalse(counter.onTap(500))
        assertFalse(counter.onTap(2_000))
        assertFalse(counter.onTap(2_500))
        assertTrue(counter.onTap(3_000))
    }
}
