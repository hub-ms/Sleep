package com.somniwave.app.domain.model

import com.somniwave.app.enum_.SleepStageType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime


/** 하룻밤 수면 리포트(측정 시작일, 기상 시각, 환경, 단계별 시간, 타임라인, 효율, 각성 횟수). */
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
     * 실제로 도움이 됐는지 되짚어보는 데 쓴다([com.somniwave.app.util.RecommendationFeedback]).
     */
    val playedMusicName: String? = null,
    /** 1분 단위 움직임·밝기(깬 원인 분석용, 로컬 전용). 없으면 null. */
    val signalTimeline: List<SignalSample>? = null,
    /** 스마트 알람이 실제로 울린 결과(로컬 전용). 스마트 알람을 안 켰으면 null. */
    val smartWake: SmartWakeResult? = null,
) {
    /** 밤사이 환경 기록과 요약. */
    data class Environment(
        val history: List<EnvironmentFeature.Snapshot>,
        val stats: EnvironmentFeature.Statistics,
        val flags: EnvironmentFeature.Flag,
    )
    /** 단계별 시간(분), 목표 수면 시간, 입면 지연. */
    data class Duration(
        val awakeMinutes: Double,
        val lightMinutes: Double,
        val deepMinutes: Double,
        val remMinutes: Double,
        val targetMinutes: Double,
        val sleepLatencyMinutes: Double
    )
}

