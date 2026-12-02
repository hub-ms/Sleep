package com.soundsleeper.app.util

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * [BcgExtractor] 가 파이썬(`bcg_device.bcg_night` → `cardioresp.hr_scalars_from_c`)과 같은 값을 내는지 대조한다.
 * 입력은 파이썬 `feature_model7.synth_accel` 과 같은 식의 결정적 합성 가속도(중력 + 호흡 + 68bpm 심박).
 */
class BcgParityTest {

    private fun synthAccel(nEp: Int): Triple<FloatArray, FloatArray, FloatArray> {
        val n = nEp * BcgExtractor.EPOCH_SAMPLES
        val ax = FloatArray(n)
        val ay = FloatArray(n)
        val az = FloatArray(n)
        var cum = 0.0
        for (i in 0 until n) {
            val t = i / 50.0
            val hrHz = 68.0 / 60 + 0.05 * sin(2 * PI * t / 90.0)
            cum += hrHz
            val phase = cum / 50.0
            val frac = phase - floor(phase)
            val beat = exp(-frac / 0.04) * sin(2 * PI * 10.0 * frac / hrHz)
            val breath = sin(2 * PI * 0.25 * t)
            ax[i] = (0.02 + 0.004 * breath + 0.0015 * beat).toFloat()
            ay[i] = (-0.05 + 0.002 * breath + 0.0010 * beat * cos(0.3 * t)).toFloat()
            az[i] = (0.998 + 0.003 * breath + 0.0020 * beat).toFloat()
        }
        return Triple(ax, ay, az)
    }

    private fun compare(name: String, exp: Array<DoubleArray>, act: Array<FloatArray>, tol: Double) {
        assertEquals(exp.size, act.size, "$name 행 수")
        val bad = mutableListOf<String>()
        for (i in exp.indices) for (j in exp[i].indices) {
            val e = exp[i][j]
            val a = act[i][j].toDouble()
            if (abs(e - a) > tol + tol * abs(e)) bad += "$name[$i][$j] exp=$e act=$a"
        }
        if (bad.isNotEmpty()) fail("다른 값 ${bad.size}개:\n" + bad.take(20).joinToString("\n"))
    }

    @Test
    fun `BCG 4열이 파이썬 bcg_device 와 같다`() {
        val (ax, ay, az) = synthAccel(BcgFixture.T)
        val c = BcgExtractor.bcgNight(ax, ay, az, BcgFixture.T)
        compare("C", BcgFixture.EXPECTED_C, c, 1e-4)
    }

    @Test
    fun `심박 스칼라 6열이 파이썬 hr_scalars_from_c 와 같다`() {
        val (ax, ay, az) = synthAccel(BcgFixture.T)
        val ch = BcgExtractor.hrScalarsFromC(BcgExtractor.bcgNight(ax, ay, az, BcgFixture.T))
        compare("CH", BcgFixture.EXPECTED_CH, ch, 1e-4)
    }

    @Test
    fun `힐베르트 포락선은 순수 사인의 진폭을 낸다`() {
        val n = 1000
        val x = DoubleArray(n) { 2.0 * sin(2 * PI * 50 * it / 1024.0) }
        val env = BcgExtractor.hilbertAbs(x)
        for (i in 100 until 900) assertEquals(2.0, env[i], 0.05, "env[$i]")
    }
}
