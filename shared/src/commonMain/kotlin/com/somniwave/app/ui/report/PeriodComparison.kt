package com.somniwave.app.ui.report

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.math.roundToInt

/**
 * 캘린더를 펼쳤을 때 "이번 주/이번 달"을 지난 주/지난 달과 비교하는 데 쓰는 계산(화면과 분리한 순수 로직).
 */
object PeriodComparison {

    /** 비교 지표. [higherIsBetter]로 증감 색(좋아짐/나빠짐)을 정한다. */
    enum class Metric(val higherIsBetter: Boolean) {
        SLEEP_MINUTES(true),
        SCORE(true),
        LATENCY_MINUTES(false),
        DEEP_RATIO(true),
        WAKE_COUNT(false),
    }

    /** 지표 하나의 이번 기간 평균([current])과 지난 기간 평균([previous], 기록 없으면 null). */
    data class Row(
        val metric: Metric,
        val current: Double,
        val previous: Double?,
        val targetSleepMinutes: Int? = null,
    ) {
        val targetRatioPercent: Int?
            get() = if (metric == Metric.SLEEP_MINUTES && (targetSleepMinutes ?: 0) > 0) {
                (current / targetSleepMinutes!! * 100.0).roundToInt()
            } else null
        val referenceRange: String? get() = when (metric) {
            Metric.SLEEP_MINUTES -> "권장 7~9시간"
            Metric.LATENCY_MINUTES -> "앱 기준 10분 이하"
            Metric.DEEP_RATIO -> "앱 기준 13~23%"
            Metric.WAKE_COUNT -> "앱 기준 0~1회"
            Metric.SCORE -> null
        }
        val delta: Double? get() = previous?.let { current - it }

        /** 좋아졌으면 true, 나빠졌으면 false, 변화가 없거나 비교 불가면 null. */
        val isImproved: Boolean?
            get() {
                val d = delta ?: return null
                if (d == 0.0) return null
                return (d > 0) == metric.higherIsBetter
            }
    }

    /** 기록이 있는 날만 평균한다(기록 없는 날을 0으로 넣으면 평균이 왜곡된다). */
    private fun <N : Number> Map<LocalDate, N>.averageOrNull(): Double? =
        values.map { it.toDouble() }.filter { it > 0.0 }.takeIf { it.isNotEmpty() }?.average()

    private fun averages(data: ReportContract.ReportData?): Map<Metric, Double?> {
        if (data == null) return Metric.entries.associateWith { null }
        // 깬 횟수는 0회도 정상 기록이라, 기록이 있는 날(점수가 있는 날) 기준으로 평균한다.
        val trackedDays = data.dailyScores.filterValues { it > 0 }.keys
        val wakeAvg = trackedDays.takeIf { it.isNotEmpty() }
            ?.map { (data.dailyWakeCounts[it] ?: 0).toDouble() }?.average()
        val deepRatioAvg = trackedDays.takeIf { it.isNotEmpty() }
            ?.mapNotNull { date ->
                val deep = data.dailyDeepMinutes[date] ?: return@mapNotNull null
                val asleep = data.dailySleepMinutes[date] ?: return@mapNotNull null
                if (asleep <= 0.0) null else deep / asleep * 100.0
            }?.takeIf { it.isNotEmpty() }?.average()
        return mapOf(
            Metric.SLEEP_MINUTES to data.dailySleepMinutes.averageOrNull(),
            Metric.SCORE to data.dailyScores.averageOrNull(),
            Metric.LATENCY_MINUTES to data.dailySleepLatencyMinutes.averageOrNull(),
            Metric.DEEP_RATIO to deepRatioAvg,
            Metric.WAKE_COUNT to wakeAvg,
        )
    }

    /** 이번 기간에 기록이 있는 지표만 행으로 만든다. */
    fun build(
        current: ReportContract.ReportData?,
        previous: ReportContract.ReportData?,
        useReferenceRanges: Boolean = false,
        targetSleepMinutes: Int = 450,
    ): List<Row> {
        val cur = averages(current)
        val prev = if (useReferenceRanges) emptyMap() else averages(previous)
        return Metric.entries.mapNotNull { metric ->
            val c = cur[metric] ?: return@mapNotNull null
            Row(
                metric = metric,
                current = c,
                previous = prev[metric],
                targetSleepMinutes = targetSleepMinutes.takeIf { metric == Metric.SLEEP_MINUTES },
            )
        }
    }

    /** 추세 그래프용: [start]부터 [days]일의 일별 점수(기록 없는 날은 null). */
    fun dailyScoreSeries(data: ReportContract.ReportData?, start: LocalDate, days: Int): List<Int?> =
        (0 until days).map { offset ->
            val date = start.plus(offset, DateTimeUnit.DAY)
            data?.dailyScores?.get(date)?.takeIf { it > 0 }
        }
}

