package com.soundsleeper.app.ui.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TripleTapDetectorTest {

    private fun TripleTapDetector.tapsAt(vararg times: Long): List<Boolean> = times.map { onTap(it) }

    @Test
    fun `간격 안에서 세 번 탭하면 세 번째에만 발동한다`() {
        val detector = TripleTapDetector(windowMillis = 600)
        assertEquals(listOf(false, false, true), detector.tapsAt(0, 300, 600))
    }

    @Test
    fun `두 번만 탭하면 발동하지 않는다`() {
        val detector = TripleTapDetector(windowMillis = 600)
        assertFalse(detector.tapsAt(0, 200).any { it })
    }

    @Test
    fun `간격을 넘긴 탭은 처음부터 다시 센다`() {
        val detector = TripleTapDetector(windowMillis = 600)
        // 0, 200 다음 1000 은 간격 초과 → 1000 부터 1회로 다시 센다.
        assertEquals(listOf(false, false, false, false, true), detector.tapsAt(0, 200, 1000, 1200, 1400))
    }

    @Test
    fun `발동 직후 네 번째 탭은 다시 발동하지 않는다`() {
        val detector = TripleTapDetector(windowMillis = 600)
        assertEquals(listOf(false, false, true, false, false, true), detector.tapsAt(0, 100, 200, 300, 400, 500))
    }

    @Test
    fun `reset 하면 쌓인 횟수를 버린다`() {
        val detector = TripleTapDetector(windowMillis = 600)
        detector.tapsAt(0, 100)
        detector.reset()
        assertFalse(detector.onTap(200))
        assertFalse(detector.onTap(300))
        assertTrue(detector.onTap(400))
    }
}
