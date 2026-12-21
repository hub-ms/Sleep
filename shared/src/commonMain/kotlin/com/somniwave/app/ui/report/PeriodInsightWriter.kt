package com.somniwave.app.ui.report

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 이번 주/이번 달 그래프 세 개(수면 시간·잠들기까지·점수 추세)를 사람 말로 풀어 주는 규칙(프리미엄 "수면 풀이" 카드).
 *
 * 화면 문구는 리소스로 바꿔야 하므로 여기서는 문장 종류와 숫자만 정한다([Line]). 기록이 하루도 없으면 빈 목록.
 *
 * 온보딩 설문 답(가장 큰 고민, 바라는 변화)이 있으면 그 사람에게 중요한 지표를 맨 앞에 둔다. 예를 들어
 * "자다가 자주 깸"을 고른 사람에게는 [Line.WakeCount] 가, "규칙적인 리듬"을 바라는 사람에게는
 * [Line.Regularity] 가 [Line.FocusIntro] 바로 뒤에 온다. 고민과 무관한 보조 지표(깸·소음·깊은 잠·규칙성)는
 * 카드를 짧게 두려고 고른 사람에게만 보여 준다.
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

        /** 설문 답에 맞춰 무엇부터 살펴봤는지 알려 주는 첫 줄. */
        data class FocusIntro(val topic: Topic) : Line

        /** 밤마다 깬 평균 횟수(소수 첫째 자리까지, ×10)와 가장 많이 깬 날. */
        data class WakeCount(val avgTimesTenths: Int, val worstDate: LocalDate, val worstCount: Int) : Line

        /** 밤사이 평균 소음과 권장치를 넘은 밤 수. */
        data class Noise(val avgDb: Int, val loudNights: Int) : Line

        /** 깊은 잠 평균(분)과 지난 기간 대비 변화(분, 비교할 기록이 없으면 null). */
        data class Deep(val avgMinutes: Int, val deltaVsPreviousMinutes: Int?) : Line

        /** 취침 시각이 평균에서 얼마나 오갔는지(표준편차, 분). */
        data class Regularity(val spreadMinutes: Int) : Line

        /** 기록일수가 부족할 때(주간 < 3일, 월간 < 7일) 보여 주는 예외 문구. */
        data class InsufficientRecords(val recordedDays: Int, val isMonth: Boolean) : Line

        /**
         * 다음 주(달)에 해 볼 실천 목표 하나. 가장 약한 지표를 골라 숫자가 있는 행동으로 바꾼다.
         * [value]: MORE_SLEEP=당길 분, FASTER_ONSET=목표 잠들기까지(분), FEWER_WAKES=목표 깬 횟수,
         * QUIETER=목표 dB, REGULAR_BEDTIME=허용 오차(분), KEEP=0.
         */
        data class NextGoal(val goal: Goal, val value: Int) : Line
    }

    /** 실천 목표 종류. */
    enum class Goal { MORE_SLEEP, FASTER_ONSET, FEWER_WAKES, QUIETER, REGULAR_BEDTIME, KEEP }

    /** 풀이가 다루는 주제. 설문 답을 이 주제로 바꿔 순서를 정한다. */
    enum class Topic { SLEEP, LATENCY, WAKE, NOISE, DEEP, REGULARITY }

    /** 고민 보기 key → 주제. */
    private val concernTopics = mapOf(
        "sleep_latency" to listOf(Topic.LATENCY),
        "frequent_waking" to listOf(Topic.WAKE),
        "noise_sensitive" to listOf(Topic.NOISE, Topic.WAKE),
        "tired_on_waking" to listOf(Topic.DEEP),
        // 잠들기 직전 습관도 목표 조언의 주제 우선순위에 반영한다.
        "phone_before_sleep" to listOf(Topic.LATENCY, Topic.REGULARITY),
        "read_before_sleep" to listOf(Topic.REGULARITY),
        "music_before_sleep" to listOf(Topic.LATENCY),
        "work_before_sleep" to listOf(Topic.LATENCY, Topic.REGULARITY),
        "relax_before_sleep" to listOf(Topic.DEEP, Topic.REGULARITY),
    )

    /** 바라는 변화 보기 key → 주제. */
    private val desiredTopics = mapOf(
        "faster_sleep_onset" to listOf(Topic.LATENCY),
        "deeper_sleep" to listOf(Topic.WAKE, Topic.DEEP),
        "refreshed_waking" to listOf(Topic.DEEP),
        "regular_rhythm" to listOf(Topic.REGULARITY),
    )

    /** 설문 답으로 주제 우선순위를 만든다(바라는 변화 → 고민 순, 중복 제거). */
    internal fun focusTopics(concernKeys: List<String>, desiredChangeKey: String?): List<Topic> =
        (desiredChangeKey?.let { desiredTopics[it] }.orEmpty() + concernKeys.flatMap { concernTopics[it].orEmpty() })
            .distinct()

    /** 권장 소음(dB). [com.somniwave.app.util.SleepAdviceAnalyzer] 의 소음 기준과 같다. */
    private const val NOISE_LIMIT_DB = 45

    /** 설문 맞춤 지표는 앞에서 최대 이만큼만(카드를 짧게). */
    private const val MAX_FOCUS_LINES = 2

    /** 카드 전체 줄 수 상한(첫 줄 FocusIntro 포함). */
    private const val MAX_LINES = 6

    /** 이보다 작은 점수 차이는 "비슷했어요"로 본다. */
    private const val TREND_THRESHOLD = 3

    fun write(
        current: ReportContract.ReportData?,
        previous: ReportContract.ReportData?,
        start: LocalDate,
        days: Int,
        goalMinutes: Int,
        concernKeys: List<String> = emptyList(),
        desiredChangeKey: String? = null,
    ): List<Line> {
        val data = current ?: return emptyList()
        val dates = (0 until days).map { start.plus(it, DateTimeUnit.DAY) }
        val scored = dates.mapNotNull { d -> data.dailyScores[d]?.takeIf { it > 0 }?.let { d to it } }
        if (scored.isEmpty()) return emptyList()

        val recordedCount = scored.size
        if (days <= 7 && recordedCount < 3) {
            return listOf(Line.InsufficientRecords(recordedCount, isMonth = false))
        }
        if (days > 7 && recordedCount < 7) {
            return listOf(Line.InsufficientRecords(recordedCount, isMonth = true))
        }

        val byTopic = mutableMapOf<Topic, Line>()
        val tail = mutableListOf<Line>()

        val sleeps = dates.mapNotNull { data.dailySleepMinutes[it]?.takeIf { m -> m > 0 } }
        if (sleeps.isNotEmpty()) {
            val avg = sleeps.average().roundToInt()
            byTopic[Topic.SLEEP] = Line.SleepVsGoal(avg, goalMinutes, avg - goalMinutes)
        }

        val latencies = dates.mapNotNull { d -> data.dailySleepLatencyMinutes[d]?.takeIf { it > 0 }?.let { d to it } }
        if (latencies.isNotEmpty()) {
            val worst = latencies.maxBy { it.second }
            byTopic[Topic.LATENCY] = Line.Latency(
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
        tail += Line.ScoreTrend(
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
            tail += Line.VsPrevious((scored.map { it.second }.average() - prevScore).roundToInt())
        }

        val focus = focusTopics(concernKeys, desiredChangeKey)
        val scoredDates = scored.map { it.first }
        if (Topic.WAKE in focus) wakeLine(data, scoredDates)?.let { byTopic[Topic.WAKE] = it }
        if (Topic.NOISE in focus) noiseLine(data, scoredDates)?.let { byTopic[Topic.NOISE] = it }
        if (Topic.DEEP in focus) deepLine(data, previous, scoredDates)?.let { byTopic[Topic.DEEP] = it }
        if (Topic.REGULARITY in focus) regularityLine(data, scoredDates)?.let { byTopic[Topic.REGULARITY] = it }

        val lines = mutableListOf<Line>()
        val shownFocus = focus.filter { it in byTopic }.take(MAX_FOCUS_LINES)
        if (shownFocus.isNotEmpty()) lines += Line.FocusIntro(shownFocus.first())
        shownFocus.forEach { topic -> lines += byTopic.getValue(topic) }
        listOf(Topic.SLEEP, Topic.LATENCY).forEach { topic ->
            if (topic !in shownFocus) byTopic[topic]?.let { lines += it }
        }
        lines += tail
        // 풀이 끝에는 늘 "다음 주(달) 실천 목표" 한 줄을 둔다 — 읽고 끝나지 않고 무엇을 할지 남도록.
        val goal = nextGoal(data, scoredDates, goalMinutes, focus)
        return lines.take(MAX_LINES - 1) + goal
    }

    /** 잠들기까지 이 분을 넘으면 목표로 삼는다. */
    private const val LATENCY_GOAL_TRIGGER_MINUTES = 20
    /** 평균 깬 횟수가 이보다 많으면 목표로 삼는다. */
    private const val WAKE_GOAL_TRIGGER = 2.0
    /** 취침 시각 표준편차가 이 분을 넘으면 목표로 삼는다. */
    private const val REGULARITY_GOAL_TRIGGER_MINUTES = 45
    /** 목표 수면보다 이 분 넘게 부족하면 목표로 삼는다. */
    private const val SLEEP_SHORTFALL_TRIGGER_MINUTES = 20

    /**
     * 가장 약한 지표를 골라 실천 목표로 만든다. 설문에서 고른 주제가 약하면 그것부터, 아니면
     * 수면 시간 → 잠들기까지 → 깸 → 소음 → 규칙성 순으로 본다. 모두 괜찮으면 KEEP(지금 리듬 유지).
     */
    internal fun nextGoal(
        data: ReportContract.ReportData,
        dates: List<LocalDate>,
        goalMinutes: Int,
        focus: List<Topic>,
    ): Line.NextGoal {
        val candidates = mutableMapOf<Topic, Line.NextGoal>()
        val sleeps = dates.mapNotNull { data.dailySleepMinutes[it]?.takeIf { m -> m > 0 } }
        if (sleeps.isNotEmpty()) {
            val shortfall = goalMinutes - sleeps.average().roundToInt()
            if (shortfall > SLEEP_SHORTFALL_TRIGGER_MINUTES) {
                // 한 번에 당기기 부담 없는 폭: 15분 단위로 올려 최대 1시간.
                val advance = (((shortfall + 14) / 15) * 15).coerceAtMost(60)
                candidates[Topic.SLEEP] = Line.NextGoal(Goal.MORE_SLEEP, advance)
            }
        }
        val latencies = dates.mapNotNull { data.dailySleepLatencyMinutes[it]?.takeIf { m -> m > 0 } }
        if (latencies.isNotEmpty()) {
            val avg = latencies.average().roundToInt()
            if (avg > LATENCY_GOAL_TRIGGER_MINUTES) {
                // 지금보다 10분 짧게, 하지만 15분 아래로는 잡지 않는다.
                candidates[Topic.LATENCY] = Line.NextGoal(Goal.FASTER_ONSET, (avg - 10).coerceAtLeast(15))
            }
        }
        val wakes = dates.mapNotNull { data.dailyWakeCounts[it] }
        if (wakes.isNotEmpty() && wakes.average() > WAKE_GOAL_TRIGGER) {
            candidates[Topic.WAKE] = Line.NextGoal(Goal.FEWER_WAKES, (wakes.average().roundToInt() - 1).coerceAtLeast(1))
        }
        val noises = dates.mapNotNull { data.dailyAvgNoises[it]?.takeIf { db -> db > 0f } }
        if (noises.count { it > NOISE_LIMIT_DB } >= 2) {
            candidates[Topic.NOISE] = Line.NextGoal(Goal.QUIETER, NOISE_LIMIT_DB)
        }
        regularityLine(data, dates)?.takeIf { it.spreadMinutes > REGULARITY_GOAL_TRIGGER_MINUTES }?.let {
            candidates[Topic.REGULARITY] = Line.NextGoal(Goal.REGULAR_BEDTIME, 30)
        }
        val order = focus + listOf(Topic.SLEEP, Topic.LATENCY, Topic.WAKE, Topic.NOISE, Topic.REGULARITY)
        return order.firstNotNullOfOrNull { candidates[it] } ?: Line.NextGoal(Goal.KEEP, 0)
    }

    private fun wakeLine(data: ReportContract.ReportData, dates: List<LocalDate>): Line.WakeCount? {
        val counts = dates.mapNotNull { d -> data.dailyWakeCounts[d]?.let { d to it } }
        if (counts.isEmpty()) return null
        val worst = counts.maxBy { it.second }
        return Line.WakeCount((counts.map { it.second }.average() * 10).roundToInt(), worst.first, worst.second)
    }

    private fun noiseLine(data: ReportContract.ReportData, dates: List<LocalDate>): Line.Noise? {
        val noises = dates.mapNotNull { data.dailyAvgNoises[it]?.takeIf { db -> db > 0f } }
        if (noises.isEmpty()) return null
        return Line.Noise(noises.average().roundToInt(), noises.count { it > NOISE_LIMIT_DB })
    }

    private fun deepLine(
        data: ReportContract.ReportData,
        previous: ReportContract.ReportData?,
        dates: List<LocalDate>,
    ): Line.Deep? {
        val deeps = dates.mapNotNull { data.dailyDeepMinutes[it]?.takeIf { m -> m > 0 } }
        if (deeps.isEmpty()) return null
        val avg = deeps.average()
        val prevAvg = previous?.dailyDeepMinutes?.values?.filter { it > 0 }?.takeIf { it.isNotEmpty() }?.average()
        return Line.Deep(avg.roundToInt(), prevAvg?.let { (avg - it).roundToInt() })
    }

    /** 3일 이상 기록이 있을 때만. 자정을 넘긴 취침은 "그 밤의 늦은 시각"으로 이어 붙인다. */
    private fun regularityLine(data: ReportContract.ReportData, dates: List<LocalDate>): Line.Regularity? {
        val minutes = dates.mapNotNull { data.dailyBedTimes[it]?.let(::minutesIntoNight) }
        if (minutes.size < 3) return null
        val mean = minutes.average()
        val sd = sqrt(minutes.map { (it - mean) * (it - mean) }.average())
        return Line.Regularity(sd.roundToInt())
    }

    private fun minutesIntoNight(t: LocalDateTime): Double {
        val m = t.hour * 60 + t.minute
        return (if (t.hour < 12) m + 24 * 60 else m).toDouble()
    }
}
