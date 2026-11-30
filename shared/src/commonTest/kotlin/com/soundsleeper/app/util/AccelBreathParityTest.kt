package com.soundsleeper.app.util

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * [AccelBreathExtractor] 가 파이썬(`ml/experiments/accel_breath_stream_check.py`)과
 * 같은 값을 내는지 대조한다. fixture 는 `python ml/script/stacker.py fixture` 가 만든다.
 */
class AccelBreathParityTest {

    @Test
    fun `데시메이션 FIR 은 scipy resample_poly 기본 필터와 같다`() {
        // firwin(501, 1/25, kaiser 5) × 4 — 합은 UP(4), 대칭, 가운데 탭이 최대다.
        val h = AccelBreathExtractor.FIR
        assertEquals(501, h.size)
        assertEquals(4.0, h.sum(), 1e-9)
        for (i in 0 until h.size / 2) assertEquals(h[i], h[h.size - 1 - i], 1e-15)
        assertEquals(h.indices.maxByOrNull { h[it] }, h.size / 2)
    }

    @Test
    fun `가속도 호흡은 파이썬 스트리밍 절차와 같은 6열을 낸다`() {
        val extractor = AccelBreathExtractor()
        val failures = mutableListOf<String>()
        for (ep in 0 until AccelBreathFixture.ACCEL_EPOCHS) {
            val epoch = List(1500) { i ->
                val t = (ep * 1500 + i) / 50.0
                floatArrayOf(
                    (0.0003 * sin(2 * PI * 1.7 * t)).toFloat(),
                    (0.0003 * cos(2 * PI * 2.3 * t)).toFloat(),
                    (1.0 + 0.002 * sin(2 * PI * 0.25 * t) + 0.0005 * sin(2 * PI * 3.1 * t)).toFloat(),
                )
            }
            val out = extractor.process(epoch)
            val exp = AccelBreathFixture.ACCEL_EXPECTED[ep]
            for (c in exp.indices) {
                // 앱은 float32 로 신호를 받는다(파이썬은 float64) — 0.0003g 진폭 대비 반올림 오차 여유를 둔다.
                val tol = 2e-3 + 2e-2 * abs(exp[c])
                if (abs(exp[c] - out[c]) > tol) failures += "epoch=$ep col=$c expected=${exp[c]} actual=${out[c]}"
            }
        }
        if (failures.isNotEmpty()) fail("파이썬과 다른 값 ${failures.size}개:\n" + failures.joinToString("\n"))
    }
}
