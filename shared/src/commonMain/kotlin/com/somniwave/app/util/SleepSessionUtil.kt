package com.somniwave.app.util

import com.somniwave.app.data.sleep.SleepStatisticsCalculator
import com.somniwave.app.domain.model.SleepSession
import com.somniwave.app.ui.report.ReportContract
import kotlinx.datetime.TimeZone
import kotlinx.datetime.Instant
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes

/** 저장된 수면 세션을 리포트 화면용 데이터로 바꾸는 도우미. */
object SleepSessionUtil {
    /** 잠든 시간(얕은+깊은+렘, 분). */
    val SleepSession.asleepMinutes: Double
        get() = duration.lightMinutes + duration.deepMinutes + duration.remMinutes

    /** 밤사이 호흡수(분당) 중앙값. 호흡 기록이 없으면 null. */
    val SleepSession.medianBreathRate: Double?
        get() {
            val rates = signalTimeline?.mapNotNull { it.breathRate?.toDouble() }?.sorted().orEmpty()
            if (rates.isEmpty()) return null
            val mid = rates.size / 2
            return if (rates.size % 2 == 1) rates[mid] else (rates[mid - 1] + rates[mid]) / 2.0
        }

    /** 리포트 "수면 점수". [SleepStatisticsCalculator.sleepScore] 참고. */
    val SleepSession.sleepScore: Int
        get() = SleepStatisticsCalculator.sleepScore(duration, wakeCount, medianBreathRate)

    /**
     * 날짜별로 잠든 시간이 가장 긴 세션 하나만 남긴다(낮잠·중단 후 재측정 등으로 하루에 세션이 여럿일 때).
     * 주/월 평균은 이 대표 세션만 쓰고, 세션이 있었던 날 수로 나눈다.
     */
    fun List<SleepSession>.longestPerDay(): List<SleepSession> =
        groupBy { it.date }.values.mapNotNull { day -> day.maxByOrNull { it.asleepMinutes } }.sortedBy { it.date }

    /**
     * DB에 저장된 [SleepSession] 도메인 모델을 리포트 화면이 그리는 [ReportContract.ReportData]로 변환한다.
     * 취침 시각은 타임라인의 첫 구간 시작 시각으로, 기상 시각은 취침 시각 + 침대에 있던 총 시간으로 계산한다.
     */
    fun SleepSession.toReportData(): ReportContract.ReportData {
        val tz = TimeZone.currentSystemDefault()
        
        // 💡 실제 저장된 날짜(this.date)를 우선 사용하도록 수정하여 데이터 불일치 방지
        val actualDate = this.date 

        val firstStage = stageTimeline.firstOrNull()
        val bedTime = firstStage?.startTime ?: date.atTime(22, 0)

        val sleepMinutes = duration.lightMinutes + duration.deepMinutes + duration.remMinutes
        val timeInBed = duration.awakeMinutes + duration.sleepLatencyMinutes + sleepMinutes
        val calculatedWakeTime = bedTime
            .toInstant(tz)
            .plus(timeInBed.minutes)
            .toLocalDateTime(tz)
        // 스마트 알람 리포트에는 설정 범위(15/30/60분)가 아니라 실제로 알람이 울린 시각을 표시한다.
        val wakeTime = smartWake?.firedAtMillis
            ?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(tz) }
            ?: calculatedWakeTime


        return ReportContract.ReportData(
            sessionId = sessionId,
            environmentHistory = environment.history,
            bedTime = bedTime,
            wakeTime = wakeTime,
            awakeMinutes = duration.awakeMinutes,
            lightMinutes = duration.lightMinutes,
            deepMinutes = duration.deepMinutes,
            remMinutes = duration.remMinutes,
            targetMinutes = duration.targetMinutes,
            sleepMinutes = sleepMinutes,
            sleepLatencyMinutes = duration.sleepLatencyMinutes,
            stageTimeline = stageTimeline,
            wakeCount = wakeCount,
            sleepScore = sleepScore,
            avgNoise = environment.stats.noise.avg,
            isNoiseDanger = environment.flags.isNoiseDanger,

            dailyBedTimes = mapOf(actualDate to bedTime),
            dailyWakeTimes = mapOf(actualDate to wakeTime),
            dailySleepMinutes = mapOf(actualDate to sleepMinutes),
            dailyScores = mapOf(actualDate to sleepScore),
            dailySleepLatencyMinutes = mapOf(actualDate to duration.sleepLatencyMinutes),
            dailyWakeCounts = mapOf(actualDate to wakeCount),
            dailyAvgNoises = mapOf(actualDate to environment.stats.noise.avg),
            dailyDeepMinutes = mapOf(actualDate to duration.deepMinutes),
            totalWakeCount = wakeCount,
            playedMusicName = playedMusicName,
            signalTimeline = signalTimeline,
            smartWake = smartWake,
        )
    }
}
