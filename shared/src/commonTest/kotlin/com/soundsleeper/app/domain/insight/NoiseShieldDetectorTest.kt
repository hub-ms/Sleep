package com.soundsleeper.app.domain.insight

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NoiseShieldDetectorTest {

    /** 조용한 방(35dB)으로 기준선을 잡아 둔 감지기와 다음 시각. */
    private fun warmed(): Pair<NoiseShieldDetector, Long> {
        val d = NoiseShieldDetector()
        var t = 0L
        repeat(NoiseShieldDetector.WARMUP_SAMPLES) {
            d.feed(35f, t, isAsleep = true)
            t += 1000
        }
        return d to t
    }

    @Test
    fun `기준선보다 크게 튀는 소리에 발동한다`() {
        val (d, t) = warmed()
        assertTrue(d.feed(60f, t, isAsleep = true))
    }

    @Test
    fun `작은 변화에는 발동하지 않는다`() {
        val (d, t) = warmed()
        assertFalse(d.feed(42f, t, isAsleep = true))
    }

    @Test
    fun `기준선이 잡히기 전에는 발동하지 않는다`() {
        val d = NoiseShieldDetector()
        d.feed(35f, 0, isAsleep = true)
        assertFalse(d.feed(70f, 1000, isAsleep = true))
    }

    @Test
    fun `잠들기 전에는 발동하지 않는다`() {
        val (d, t) = warmed()
        assertFalse(d.feed(70f, t, isAsleep = false))
    }

    @Test
    fun `쿨다운 동안에는 다시 발동하지 않고, 지나면 다시 발동한다`() {
        val (d, t) = warmed()
        assertTrue(d.feed(65f, t, isAsleep = true))
        // 우리 마스킹 소리를 마이크가 다시 들어도 재발동하지 않는다.
        assertFalse(d.feed(65f, t + 30_000, isAsleep = true))
        assertTrue(d.feed(65f, t + NoiseShieldDetector.COOLDOWN_MILLIS + 1000, isAsleep = true))
    }

    @Test
    fun `스파이크가 기준선을 끌어올리지 않는다`() {
        val (d, t) = warmed()
        val before = d.currentBaseline!!
        d.feed(42f, t, isAsleep = false) // 작은 변화는 반영
        d.feed(80f, t + 1000, isAsleep = false) // 잠들기 전 스파이크는 반영하지 않음
        assertTrue(d.currentBaseline!! < before + 1f)
    }
}
