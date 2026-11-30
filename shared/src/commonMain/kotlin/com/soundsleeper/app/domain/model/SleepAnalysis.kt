package com.soundsleeper.app.domain.model

import com.soundsleeper.app.enum_.PredictionStageType

/** 30초 창 하나의 수면 단계 예측(시각, 단계, 창 길이, 신뢰도, 그때의 환경). */
data class SleepAnalysis(
    val timestamp: Long,
    val predictionStageType: PredictionStageType,
    val windowDurationMs: Long = 0L,
    val confidence: Float? = null,
    val isSleepOnsetCandidate: Boolean = false,
    val environmentFeature: EnvironmentFeature? = null
)