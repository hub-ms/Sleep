package com.soundsleeper.app.util

import com.soundsleeper.app.ui.report.ReportContract
import com.soundsleeper.app.util.SleepAdviceAnalyzer.FindingCode
import com.soundsleeper.app.util.SleepAdviceAnalyzer.Severity

/**
 * 리포트 수면 점수 아래에 보여 줄 "오늘의 수면 상태" — 무료 사용자에게도 주는 제한된 규칙 기반 요약.
 *
 * 점수 구간으로 한 줄 총평([Headline])을 고르고, 잘된 점(긍정)과 아쉬운 점(부정)을 짧은 상태 태그
 * ([Point])로 최대 [MAX_POINTS]개 붙인다.
 *
 * 🐛 예전에는 [SleepAdviceAnalyzer]의 부정 판정만 붙여서, 점수 게이지는 "좋은 수면이었어요"인데
 * 아래 태그는 "잠들기까지 오래 걸림·수면 시간 부족"뿐인 모순된 화면이 나왔다. 이제 태그 순서와
 * 구성을 점수 구간(게이지 문구와 같은 81/61/41 경계)에 맞춘다.
 * - 좋은 밤(61점 이상): 잘된 점을 먼저 보여 주고, 아쉬운 점은 있으면 1개만 덧붙인다.
 * - 그 밖: 아쉬운 점을 먼저 보여 주고, 남는 자리에 잘된 점.
 */
object SleepStatusSummarizer {
    const val MAX_POINTS = 2

    /** 게이지 문구(SleepScoreHalfDonut)와 같은 경계. */
    const val GOOD_SCORE = 61
    private const val GREAT_SCORE = 81
    private const val FAIR_SCORE = 41

    enum class Headline { GREAT, GOOD, FAIR, POOR }

    /** 짧은 상태 태그. 화면은 이 값을 문자열 리소스로 바꿔 보여 준다. */
    enum class Point(val isPositive: Boolean) {
        LONG_LATENCY(false),
        FREQUENT_WAKING(false),
        LOW_DEEP_SLEEP(false),
        NOISY(false),
        SHORT_SLEEP(false),
        LOW_EFFICIENCY(false),
        QUICK_SLEEP_ONSET(true),
        ENOUGH_SLEEP(true),
        GOOD_DEEP_SLEEP(true),
        HIGH_EFFICIENCY(true),
        RARELY_WOKE(true),
    }

    data class Summary(val headline: Headline, val points: List<Point>)

    /**
     * @param score 게이지에 보이는 점수. 화면이 다른 출처(일별 점수 맵)의 점수를 보여 줄 수 있어
     * 같은 값을 넘겨 문구와 태그가 어긋나지 않게 한다. 기본값은 [ReportContract.ReportData.sleepScore].
     */
    fun summarize(
        data: ReportContract.ReportData,
        score: Int = data.sleepScore,
        /** "충분히 잤어요" 기준(분). 온보딩 설문의 목표 수면 시간을 넘긴다. */
        goalMinutes: Int = ENOUGH_SLEEP_MINUTES.toInt(),
    ): Summary {
        val headline = when {
            score >= GREAT_SCORE -> Headline.GREAT
            score >= GOOD_SCORE -> Headline.GOOD
            score >= FAIR_SCORE -> Headline.FAIR
            else -> Headline.POOR
        }
        val negatives = SleepAdviceAnalyzer.analyze(data)
            .sortedByDescending { severityRank(it.severity) }
            .mapNotNull { pointFor(it.code) }
            .distinct()
        val positives = positivesFor(data, goalMinutes)

        val points = if (score >= GOOD_SCORE) {
            // 잘된 점이 앞, 아쉬운 점은 있으면 딱 하나만 뒤에 붙인다.
            val negative = negatives.take(1)
            positives.take(MAX_POINTS - negative.size) + negative
        } else {
            (negatives + positives).take(MAX_POINTS)
        }
        return Summary(headline, points)
    }

    /** 잘된 점. 기준은 [SleepAdviceAnalyzer] 의 경고 기준보다 확실히 좋은 쪽으로 잡는다. */
    private fun positivesFor(data: ReportContract.ReportData, goalMinutes: Int): List<Point> {
        val totalMinutes = data.awakeMinutes + data.lightMinutes + data.deepMinutes + data.remMinutes
        if (totalMinutes <= 0 || data.sleepMinutes <= 0) return emptyList()
        val efficiency = data.sleepMinutes / totalMinutes * 100
        val deepRatio = data.deepMinutes / data.sleepMinutes
        return buildList {
            if (data.sleepMinutes >= goalMinutes) add(Point.ENOUGH_SLEEP)
            if (data.sleepLatencyMinutes in 0.0..QUICK_ONSET_MINUTES) add(Point.QUICK_SLEEP_ONSET)
            if (deepRatio >= GOOD_DEEP_RATIO) add(Point.GOOD_DEEP_SLEEP)
            if (efficiency >= HIGH_EFFICIENCY_PERCENT) add(Point.HIGH_EFFICIENCY)
            if (data.wakeCount <= RARE_WAKE_COUNT) add(Point.RARELY_WOKE)
        }
    }

    private fun pointFor(code: FindingCode): Point? = when (code) {
        FindingCode.LONG_SLEEP_LATENCY -> Point.LONG_LATENCY
        FindingCode.FREQUENT_AWAKENING -> Point.FREQUENT_WAKING
        FindingCode.LOW_DEEP_SLEEP -> Point.LOW_DEEP_SLEEP
        FindingCode.NOISY_ENVIRONMENT -> Point.NOISY
        FindingCode.SHORT_TOTAL_SLEEP -> Point.SHORT_SLEEP
        FindingCode.LOW_SLEEP_EFFICIENCY -> Point.LOW_EFFICIENCY
        else -> null
    }

    private fun severityRank(severity: Severity): Int = when (severity) {
        Severity.CRITICAL -> 2
        Severity.WARNING -> 1
        Severity.INFO -> 0
    }

    private const val ENOUGH_SLEEP_MINUTES = 7 * 60.0
    private const val QUICK_ONSET_MINUTES = 15.0
    private const val GOOD_DEEP_RATIO = 0.18
    private const val HIGH_EFFICIENCY_PERCENT = 90.0
    private const val RARE_WAKE_COUNT = 1
}
