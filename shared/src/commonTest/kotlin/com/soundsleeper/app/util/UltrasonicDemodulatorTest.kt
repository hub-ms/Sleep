package com.soundsleeper.app.util

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * [UltrasonicDemodulator]가 `ml/script/ultrasonic_breath_sensing.py`의 `selftest`와 같은
 * 방식으로 검증되는지 고정한다 — 진짜 호흡수를 아는 합성 신호를 넣고 복조로 되찾은 값이
 * 맞는지 본다. 파이썬 쪽은 이 방식으로 오차 0을 확인했다(90초, 15회/분).
 *
 * 여기는 스트리밍(인과적) 버전이라 파이썬의 영위상(filtfilt) 버전만큼 깨끗하지는
 * 않을 수 있어 허용 오차를 조금 둔다 — 그래도 "대략 맞는 주파수를 찾는가"는 검증된다.
 */
class UltrasonicDemodulatorTest {

    @Test
    fun `합성 신호의 호흡수를 복조로 되찾는다`() {
        val sampleRateHz = 48000
        val carrierHz = 18000.0
        val seconds = 90
        val n = sampleRateHz * seconds

        val trueBreathHz = 15.0 / 60.0 // 분당 15회
        val phaseModAmplitude = 0.4

        val demod = UltrasonicDemodulator(sampleRateHz, carrierHz)
        val rng = Random(0)
        val breath = DoubleArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRateHz
            val truePhase = phaseModAmplitude * sin(2.0 * PI * trueBreathHz * t)
            val clean = cos(2.0 * PI * carrierHz * t + truePhase)
            val noise = rng.nextDouble(-1.0, 1.0) * 0.3
            breath[i] = demod.processSample(clean + noise)
        }

        // 워밍업 구간(필터가 안정화되기 전 10초)은 버리고 피크 간격으로 주파수를 추정한다.
        val warmupSamples = sampleRateHz * 10
        val stable = breath.copyOfRange(warmupSamples, n)

        val estimatedHz = dominantFrequencyByZeroCrossing(stable, sampleRateHz)
        val estimatedBpm = estimatedHz * 60.0
        val trueBpm = trueBreathHz * 60.0

        assertTrue(
            kotlin.math.abs(estimatedBpm - trueBpm) < 2.0,
            "진짜 ${trueBpm}회/분 vs 복조로 되찾은 ${estimatedBpm}회/분 — 차이가 너무 큽니다"
        )
    }

    /** 0을 가로지르는 간격(상승 교차 사이 평균 주기)으로 주파수를 추정한다 — FFT 없이 가볍게. */
    private fun dominantFrequencyByZeroCrossing(x: DoubleArray, sampleRateHz: Int): Double {
        val crossings = mutableListOf<Int>()
        for (i in 1 until x.size) {
            if (x[i - 1] < 0.0 && x[i] >= 0.0) crossings.add(i)
        }
        if (crossings.size < 2) return 0.0
        val periodsSamples = crossings.zipWithNext { a, b -> (b - a).toDouble() }
        val avgPeriodSamples = periodsSamples.average()
        return sampleRateHz / avgPeriodSamples
    }
}
