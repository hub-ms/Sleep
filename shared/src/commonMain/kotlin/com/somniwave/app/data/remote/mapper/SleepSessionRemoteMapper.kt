package com.somniwave.app.data.remote.mapper

import com.somniwave.app.data.remote.dto.request.SleepSessionRequest
import com.somniwave.app.data.sleep.SleepStatisticsCalculator
import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.domain.model.SleepSession
import com.somniwave.app.domain.model.Stats
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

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
    stages = stageTimeline,
    wakeTime = wakeTime,
    targetMinutes = duration.targetMinutes,
    playedMusicName = playedMusicName,
    noiseHistory = environment.history,
    noiseStats = environment.stats,
    noiseFlags = environment.flags,
)

/**
 * 서버 백업을 로컬 리포트로 되돌린다(재로그인·로그인 수단 전환 시 기록 복원).
 *
 * 깬 원인용 움직임·밝기([SleepSession.signalTimeline])와 스마트 알람 결과는 원래 기기에만 두는 값이라
 * 복원되지 않는다. 12-10 이전 앱이 올린 백업에는 소음 기록·기상 시각도 없어서 요약값으로 채운다.
 */
fun SleepSessionRequest.toDomain(calculator: SleepStatisticsCalculator): SleepSession {
    val duration = SleepSession.Duration(
        awakeMinutes = awakeMinutes,
        lightMinutes = lightSleepMinutes,
        deepMinutes = deepSleepMinutes,
        remMinutes = remSleepMinutes,
        targetMinutes = targetMinutes ?: SleepStatisticsCalculator.DEFAULT_TARGET_MINUTES,
        sleepLatencyMinutes = sleepLatencyMinutes,
    )
    val tz = TimeZone.currentSystemDefault()
    val derivedWake = stages.maxByOrNull { it.startTime }?.let { last ->
        (last.startTime.toInstant(tz) + last.duration).toLocalDateTime(tz)
    } ?: Instant.fromEpochMilliseconds(createdAt).toLocalDateTime(tz)
    val avg = avgNoiseDb ?: 0f
    return SleepSession(
        sessionId = sessionId,
        date = date,
        wakeTime = wakeTime ?: derivedWake,
        environment = SleepSession.Environment(
            history = noiseHistory.orEmpty(),
            stats = noiseStats ?: EnvironmentFeature.Statistics(noise = Stats(avg = avg, min = avg, max = avg)),
            flags = noiseFlags ?: EnvironmentFeature.Flag(isNoiseDanger = false),
        ),
        duration = duration,
        stageTimeline = stages.sortedBy { it.startTime },
        stagesDistribution = calculator.calculateStagesDistribution(duration),
        sleepEfficiency = sleepEfficiency,
        wakeCount = wakeCount,
        createdAt = createdAt,
        playedMusicName = playedMusicName,
    )
}
