package com.soundsleeper.app.ui.report

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 이번 주/이번 달 그래프 세 개(수면 시간·잠들기까지·점수 추세)를 사람 말로 풀어 주는 규칙(프리미엄 "수면 풀이" 카드).
 *
 * 화면 문구는 리소스로 바꿔야 하므로 여기서는 문장 종류와 숫자만 정한다([Line]). 기록이 하루도 없으면 빈 목록.
 */
object PeriodInsightWriter {

    sealed interface Line {
        /** 평균 수면 시간과 설문 목표의 차이. [diffMinutes] > 0 이면 목표보다 많이 잤다. */
        data class SleepVsGoal(val avgMinutes: Int, val goalMinutes: Int, val diffMinutes: Int) : Line

        /** 잠들기까지 평균과 가장 오래 걸린 날. */
        data class Latency(val avgMinutes: Int, val worstDate: LocalDate, val worstMinutes: Int) : Line

        /** 기간 전반·후반 평균 점수 비교와 최고·최저일. [trend]: 1 오름, -1 내림, 0 비슷. */
        data class ScoreTrend(
            val trend: Int,
            val changePoints: Int,
            val bestDate: LocalDate,
            val bestScore: Int,
            val worstDate: LocalDate,
            val worstScore: Int,
        ) : Line

        /** 지난 기간 대비 평균 점수 변화. */
        data class VsPrevious(val deltaPoints: Int) : Line
    }

    /** 이보다 작은 점수 차이는 "비슷했어요"로 본다. */
    private const val TREND_THRESHOLD = 3

    fun write(
        current: ReportContract.ReportData?,
        previous: ReportContract.ReportData?,
        start: LocalDate,
        days: Int,
        goalMinutes: Int,
    ): List<Line> {
        val data = current ?: return emptyList()
        val dates = (0 until days).map { start.plus(it, DateTimeUnit.DAY) }
        val scored = dates.mapNotNull { d -> data.dailyScores[d]?.takeIf { it > 0 }?.let { d to it } }
        if (scored.isEmpty()) return emptyList()

        val lines = mutableListOf<Line>()

        val sleeps = dates.mapNotNull { data.dailySleepMinutes[it]?.takeIf { m -> m > 0 } }
        if (sleeps.isNotEmpty()) {
            val avg = sleeps.average().roundToInt()
            lines += Line.SleepVsGoal(avg, goalMinutes, avg - goalMinutes)
        }

        val latencies = dates.mapNotNull { d -> data.dailySleepLatencyMinutes[d]?.takeIf { it > 0 }?.let { d to it } }
        if (latencies.isNotEmpty()) {
            val worst = latencies.maxBy { it.second }
            lines += Line.Latency(
                avgMinutes = latencies.map { it.second }.average().roundToInt(),
                worstDate = worst.first,
                worstMinutes = worst.second.roundToInt(),
            )
        }

        val half = scored.size / 2
        val (firstHalf, secondHalf) = if (scored.size >= 2) scored.take(half) to scored.drop(half) else scored to scored
        val change = (secondHalf.map { it.second }.average() - firstHalf.map { it.second }.average()).roundToInt()
        val best = scored.maxBy { it.second }
        val worst = scored.minBy { it.second }
        lines += Line.ScoreTrend(
            trend = when {
                scored.size < 2 || abs(change) < TREND_THRESHOLD -> 0
                change > 0 -> 1
                else -> -1
            },
            changePoints = abs(change),
            bestDate = best.first,
            bestScore = best.second,
            worstDate = worst.first,
            worstScore = worst.second,
        )

        val prevScore = previous?.dailyScores?.values?.filter { it > 0 }?.takeIf { it.isNotEmpty() }?.average()
        if (prevScore != null) {
            lines += Line.VsPrevious((scored.map { it.second }.average() - prevScore).roundToInt())
        }
        return lines
    }
}
