package com.soundsleeper.app.testing

import com.soundsleeper.app.domain.model.EnvironmentFeature
import com.soundsleeper.app.domain.model.SleepAnalysis
import com.soundsleeper.app.domain.model.SleepSession
import com.soundsleeper.app.domain.model.SleepStage
import com.soundsleeper.app.domain.model.Stats
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.enum_.PredictionStageType
import com.soundsleeper.app.enum_.SleepStageType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.time.Duration.Companion.minutes

/** 여러 테스트가 공유하는 도메인 객체 생성기. 필요한 값만 바꿔 쓰도록 기본값을 채워 둔다. */
object TestModels {

    /** 수면 세션 하나. 기본값: 2026-11-21 밤, 수면 6시간(얕은 240 + 깊은 60 + REM 60분), 효율 88%. */
    fun session(
        sessionId: String = "session-1",
        date: LocalDate = LocalDate(2026, 11, 21),
        lightMinutes: Double = 240.0,
        deepMinutes: Double = 60.0,
        remMinutes: Double = 60.0,
        awakeMinutes: Double = 20.0,
        sleepEfficiency: Int = 88,
        wakeCount: Int = 1,
        noiseAvg: Float = 30f,
        createdAt: Long = 1_763_700_000_000L,
        stageTimeline: List<SleepStage> = emptyList(),
    ): SleepSession = SleepSession(
        sessionId = sessionId,
        date = date,
        wakeTime = LocalDateTime(2026, 11, 22, 7, 0),
        environment = SleepSession.Environment(
            history = listOf(EnvironmentFeature.Snapshot(noise = noiseAvg)),
            stats = EnvironmentFeature.Statistics(noise = Stats(avg = noiseAvg)),
            flags = EnvironmentFeature.Flag(isNoiseDanger = false),
        ),
        duration = SleepSession.Duration(
            awakeMinutes = awakeMinutes,
            lightMinutes = lightMinutes,
            deepMinutes = deepMinutes,
            remMinutes = remMinutes,
            targetMinutes = 480.0,
            sleepLatencyMinutes = 12.0,
        ),
        stageTimeline = stageTimeline,
        stagesDistribution = emptyMap(),
        sleepEfficiency = sleepEfficiency,
        wakeCount = wakeCount,
        createdAt = createdAt,
    )

    /** 타임라인 구간 하나. */
    fun stage(
        type: SleepStageType,
        start: LocalDateTime,
        minutes: Int,
        sessionId: String = "session-1",
    ) = SleepStage(sessionId = sessionId, type = type, startTime = start, duration = minutes.minutes)

    /** 30초 윈도우 예측 하나. */
    fun analysis(timestamp: Long, stage: PredictionStageType, windowMs: Long = 0L) =
        SleepAnalysis(timestamp = timestamp, predictionStageType = stage, windowDurationMs = windowMs)

    /** 로그인한 사용자. */
    fun user(userId: Long = 1L, nickname: String = "잠꾸러기") = User(
        userId = userId,
        email = "user@example.com",
        nickname = nickname,
        isPremium = false,
        isActive = true,
        lastLoginAt = null,
        createdAt = LocalDateTime(2026, 1, 1, 0, 0),
        updatedAt = null,
    )
}
