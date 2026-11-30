package com.soundsleeper.app.data.local.mapper

import com.soundsleeper.app.data.local.SleepSessionEntity
import com.soundsleeper.app.domain.model.SleepSession

/** DB 행을 수면 세션으로 바꾼다. */
fun SleepSessionEntity.toDomain() = SleepSession(
    sessionId = sessionId,
    date = date,
    wakeTime = wakeTime,

    environment = SleepSession.Environment(
        history = environmentHistory,
        stats = environmentStats,
        flags = environmentFlags,
    ),
    duration = SleepSession.Duration(
        awakeMinutes = awakeMinutes,
        lightMinutes = lightMinutes,
        deepMinutes = deepMinutes,
        remMinutes = remMinutes,
        targetMinutes = targetMinutes,
        sleepLatencyMinutes = sleepLatencyMinutes
    ),
    stageTimeline = stageTimeline,
    stagesDistribution = stagesDistribution,
    sleepEfficiency = sleepEfficiency,
    wakeCount = wakeCount,
    createdAt = createdAt,
    playedMusicName = playedMusicName,
)

/** 수면 세션을 DB 행으로 바꾼다. */
fun SleepSession.toEntity() = SleepSessionEntity(
    sessionId = sessionId,
    date = date,
    wakeTime = wakeTime,
    environmentHistory = environment.history,
    environmentStats = environment.stats,
    environmentFlags = environment.flags,

    awakeMinutes = duration.awakeMinutes,
    lightMinutes = duration.lightMinutes,
    deepMinutes = duration.deepMinutes,
    remMinutes = duration.remMinutes,
    targetMinutes = duration.targetMinutes,
    sleepLatencyMinutes = duration.sleepLatencyMinutes,

    stageTimeline = stageTimeline,
    stagesDistribution = stagesDistribution,
    wakeCount = wakeCount,
    sleepEfficiency = sleepEfficiency,

    createdAt = createdAt,
    playedMusicName = playedMusicName,
)