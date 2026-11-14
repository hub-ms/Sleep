package com.soundsleeper.app.domain.model

import com.soundsleeper.app.enum_.SleepStageType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime


data class SleepSession(
    val sessionId: String,
    val date: LocalDate,
    val wakeTime: LocalDateTime,

    val environment: Environment,
    val duration: Duration,
    val stageTimeline: List<SleepStage>,
    val stagesDistribution: Map<SleepStageType, Float>,
    val sleepEfficiency: Int,
    val wakeCount: Int,

    val createdAt: Long,
    /**
     * 이 세션 동안 재생된 수면음악 이름(없으면 null). "오늘의 추천" 트랙을 들었을 때
     * 실제로 도움이 됐는지 되짚어보는 데 쓴다([com.soundsleeper.app.util.RecommendationFeedback]).
     */
    val playedMusicName: String? = null,
) {
    data class Environment(
        val history: List<EnvironmentFeature.Snapshot>,
        val stats: EnvironmentFeature.Statistics,
        val flags: EnvironmentFeature.Flag,
    )
    data class Duration(
        val awakeMinutes: Double,
        val lightMinutes: Double,
        val deepMinutes: Double,
        val remMinutes: Double,
        val targetMinutes: Double,
        val sleepLatencyMinutes: Double
    )
}

