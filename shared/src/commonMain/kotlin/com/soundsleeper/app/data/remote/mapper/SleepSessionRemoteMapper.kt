package com.soundsleeper.app.data.remote.mapper

import com.soundsleeper.app.data.remote.dto.request.SleepSessionRequest
import com.soundsleeper.app.domain.model.SleepSession

/** 로컬 리포트를 서버 백업 요청 본문으로 바꾼다. */
fun SleepSession.toRequest() = SleepSessionRequest(
    sessionId = sessionId,
    date = date,
    awakeMinutes = duration.awakeMinutes,
    lightSleepMinutes = duration.lightMinutes,
    deepSleepMinutes = duration.deepMinutes,
    remSleepMinutes = duration.remMinutes,
    sleepLatencyMinutes = duration.sleepLatencyMinutes,
    sleepEfficiency = sleepEfficiency,
    wakeCount = wakeCount,
    createdAt = createdAt,
    updatedAt = createdAt,
    avgNoiseDb = environment.stats.noise.avg,
    stages = stageTimeline
)