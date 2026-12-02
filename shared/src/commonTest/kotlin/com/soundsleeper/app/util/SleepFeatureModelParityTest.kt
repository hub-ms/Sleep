package com.soundsleeper.app.util

import com.soundsleeper.app.platform.SleepStageClassifier
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * [SleepFeatureModel] 이 파이썬(`ml/script/feature_model7.py night_features7`)과 같은 피처(336)를 내는지 대조한다.
 * fixture 는 `python ml/script/feature_model7.py fixture` 가 만든다(스칼라·호흡은 아래 식, 심박은 BcgFixture.EXPECTED_CH).
 * 분류(트리 → 확률)는 TFLite 가 하며, 그 일치는 `feature_model7.py build` 가 실제 밤으로 검증한다.
 */
class SleepFeatureModelParityTest {

    private val hr = BcgFixture.EXPECTED_CH.map { r -> FloatArray(r.size) { r[it].toFloat() } }

    private fun night(): Pair<List<FloatArray>, List<FloatArray>> {
        val t = BcgFixture.T
        val scalars = List(t) { i -> FloatArray(19) { j -> (sin(0.07 * i + j) * (1 + j / 10.0)).toFloat() } }
        val breath = List(t) { i -> FloatArray(6) { k -> (0.5 + 0.4 * cos(0.05 * i + 2 * k)).toFloat() } }
        return scalars to breath
    }

    @Test
    fun `피처 폭이 모델 입력 폭과 같다`() {
        assertEquals(SleepStageClassifier.N_FEATURES, SleepFeatureModel.N_FEATURES)
        assertEquals(BcgFixture.EXPECTED_FEATURES[0].size, SleepFeatureModel.N_FEATURES)
    }

    @Test
    fun `피처 행렬이 파이썬 night_features 와 같다`() {
        val (s, b) = night()
        val feats = SleepFeatureModel.nightFeatures(s, b, hr)
        val failures = mutableListOf<String>()
        BcgFixture.CHECK_EPOCHS.forEachIndexed { k, e ->
            val exp = BcgFixture.EXPECTED_FEATURES[k]
            for (j in exp.indices) {
                // 입력을 float32 로 만들기 때문에(파이썬은 float64) 상대 오차 여유를 둔다.
                if (abs(exp[j] - feats[e][j]) > 1e-4 + 1e-4 * abs(exp[j])) failures += "e=$e j=$j exp=${exp[j]} act=${feats[e][j]}"
            }
        }
        if (failures.isNotEmpty()) fail("다른 피처 ${failures.size}개:\n" + failures.take(20).joinToString("\n"))
    }
}
