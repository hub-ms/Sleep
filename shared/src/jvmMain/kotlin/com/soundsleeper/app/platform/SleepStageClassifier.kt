package com.soundsleeper.app.platform

/**
 * 이 플랫폼에는 온디바이스 모델을 아직 배포하지 않습니다 — isReady()가 항상 false이므로
 * SleepAnalyzer가 추론을 시도하지 않습니다.
 */
actual class SleepStageClassifier {
    actual companion object {
        /** androidMain 과 같아야 한다(`feature_model.N_FM_FEATURES`). */
        actual const val N_FEATURES = 336
    }

    /** 모델이 없으므로 행마다 AWAKE 확률 1인 분포를 돌려준다(isReady가 false라 실제로는 호출되지 않는다). */
    actual fun classifyFeatures(features: List<DoubleArray>): List<FloatArray> =
        features.map { FloatArray(AccelChannels.NUM_CLASSES).also { it[0] = 1f } }

    /** 해제할 자원이 없다. */
    actual fun close() {}

    /** JVM에는 모델이 없어 항상 false. */
    actual fun isReady(): Boolean = false
}
