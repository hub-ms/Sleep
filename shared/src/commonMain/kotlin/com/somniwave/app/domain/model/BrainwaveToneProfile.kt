package com.somniwave.app.domain.model

import com.somniwave.app.enum_.PredictionStageType

/**
 * 수면 단계별 오디오 레이어 프리셋.
 * 주파수 차이는 스테레오 오디오 연출값이며 EEG를 실제로 동기화하거나 수면을 치료한다는 의미가 아니다.
 */
data class BrainwaveToneProfile(
    val beatFrequencyHz: Float,
    val outputLevel: Float,
) {
    init {
        require(beatFrequencyHz in MIN_BEAT_FREQUENCY_HZ..MAX_BEAT_FREQUENCY_HZ)
        require(outputLevel in 0f..MAX_OUTPUT_LEVEL)
    }

    companion object {
        const val DEFAULT_OUTPUT_LEVEL = 0.016f
        const val MIN_BEAT_FREQUENCY_HZ = 1.0f
        const val MAX_BEAT_FREQUENCY_HZ = 12.0f
        const val MAX_OUTPUT_LEVEL = 0.04f

        /**
         * 단계 전환 시 귀에 거슬리지 않도록 낮은 레벨을 사용한다.
         * 대역은 앱의 사운드 연출용 프리셋이며 임상적으로 검증된 최적 수면 주파수라는 뜻은 아니다.
         */
        fun forStage(stage: PredictionStageType): BrainwaveToneProfile = when (stage) {
            PredictionStageType.AWAKE -> BrainwaveToneProfile(beatFrequencyHz = 10.0f, outputLevel = 0.015f)
            PredictionStageType.N1 -> BrainwaveToneProfile(beatFrequencyHz = 7.0f, outputLevel = 0.021f)
            PredictionStageType.N2 -> BrainwaveToneProfile(beatFrequencyHz = 5.5f, outputLevel = 0.024f)
            PredictionStageType.REM -> BrainwaveToneProfile(beatFrequencyHz = 6.5f, outputLevel = 0.0195f)
            PredictionStageType.N3 -> BrainwaveToneProfile(beatFrequencyHz = 2.5f, outputLevel = 0.018f)
        }
    }
}
