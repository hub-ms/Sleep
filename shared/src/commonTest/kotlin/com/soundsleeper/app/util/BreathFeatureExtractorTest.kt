package com.soundsleeper.app.util

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * 앱의 호흡 피처 계산이 학습 코드(`preprocess.build_breath_features`)와 같은 값을 내는지 대조한다.
 * fixture 는 `ml/script/export_breath_fixture.py` 가 만든다.
 */
class BreathFeatureExtractorTest {

    private fun parse(s: String): DoubleArray = s.split(',').map { it.toDouble() }.toDoubleArray()

    @Test
    fun `필터 계수가 fixture 를 만든 scipy 설계와 같다`() {
        assertEquals(BreathParityFixture.SOS.size, BreathFeatureExtractor.SOS.size)
        BreathParityFixture.SOS.zip(BreathFeatureExtractor.SOS).forEach { (expected, actual) ->
            expected.zip(actual).forEach { (e, a) -> assertEquals(e, a, 1e-15) }
        }
    }

    @Test
    fun `합성 파형 전부에서 파이썬과 같은 6열을 낸다`() {
        val failures = mutableListOf<String>()
        for ((name, signal, expected) in BreathParityFixture.CASES) {
            val actual = BreathFeatureExtractor.computeBatch(parse(signal), BreathParityFixture.N_EPOCHS)
            for (epoch in expected.indices) {
                for (col in 0 until BreathFeatureExtractor.N_FEATURES) {
                    val e = expected[epoch][col]
                    val a = actual[epoch][col]
                    // 같은 식을 float64 로 계산하므로 차이는 부동소수 반올림 수준이어야 한다.
                    val tol = 1e-4f + 1e-4f * abs(e)
                    if (abs(e - a) > tol) failures += "$name epoch=$epoch col=$col expected=$e actual=$a"
                }
            }
        }
        if (failures.isNotEmpty()) fail("파이썬과 다른 값 ${failures.size}개:\n" + failures.take(20).joinToString("\n"))
    }

    @Test
    fun `규칙적인 호흡은 품질과 규칙성이 높고 호흡수가 맞게 나온다`() {
        val n = BreathFeatureExtractor.WINDOW_SAMPLES * 3
        val signal = DoubleArray(n) { sin(2 * PI * 0.25 * it / BreathFeatureExtractor.FS) }
        val last = BreathFeatureExtractor.computeBatch(signal, n / BreathFeatureExtractor.EPOCH_SAMPLES).last()
        assertEquals(0.25f, last[0], 0.02f)
        assertTrue(last[4] > 0.9f, "regularity=${last[4]}")
        assertTrue(last[BreathFeatureExtractor.QUALITY_IDX] > 0.9f, "quality=${last[BreathFeatureExtractor.QUALITY_IDX]}")
    }

    @Test
    fun `실시간 계산은 시작 과도 구간이 지나면 일괄 계산과 같은 값을 낸다`() {
        // 첫 샘플 오프셋 차이(일괄은 전체 평균, 실시간은 첫 샘플)는 필터 과도 구간에만 남는다.
        val signal = parse(BreathParityFixture.SIGNAL_REGULAR)
        val batch = BreathFeatureExtractor.computeBatch(signal, BreathParityFixture.N_EPOCHS)
        val stream = BreathFeatureStream()
        val streamed = mutableListOf<FloatArray>()
        signal.forEachIndexed { i, v ->
            stream.push(v)
            if ((i + 1) % BreathFeatureExtractor.EPOCH_SAMPLES == 0) streamed += stream.currentFeatures()
        }
        for (epoch in 6 until BreathParityFixture.N_EPOCHS) {
            for (col in 0 until BreathFeatureExtractor.N_FEATURES) {
                assertEquals(batch[epoch][col], streamed[epoch][col], 0.02f, "epoch=$epoch col=$col")
            }
        }
    }

    @Test
    fun `평평한 신호는 전부 0이라 모델 안에서 호흡 입력이 꺼진다`() {
        val features = BreathFeatureExtractor.computeBatch(DoubleArray(2880), 12)
        assertTrue(features.all { row -> row.all { it == 0f } })
    }
}
