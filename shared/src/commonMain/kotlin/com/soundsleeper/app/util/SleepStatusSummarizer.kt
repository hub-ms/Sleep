package com.soundsleeper.app.util

import com.soundsleeper.app.ui.report.ReportContract
import com.soundsleeper.app.util.SleepAdviceAnalyzer.FindingCode
import com.soundsleeper.app.util.SleepAdviceAnalyzer.Severity

/**
 * 리포트 수면 점수 아래에 보여 줄 "오늘의 수면 상태" — 무료 사용자에게도 주는 제한된 규칙 기반 요약.
 *
 * 점수 구간으로 한 줄 총평([Headline])을 고르고, [SleepAdviceAnalyzer]의 전역 규칙 판정 중
 * 심각한 것부터 최대 [MAX_POINTS]개를 짧은 상태 태그([Point])로 붙인다. 개인 기준선·요일 패턴·
 * 실천 조언 같은 깊은 분석은 프리미엄 AI 조언 카드의 몫이라 여기서는 쓰지 않는다.
 */
object SleepStatusSummarizer {
    const val MAX_POINTS = 2

    enum class Headline { GREAT, GOOD, FAIR, POOR }

    /** 짧은 상태 태그. 화면은 이 값을 문자열 리소스로 바꿔 보여 준다. */
    enum class Point { LONG_LATENCY, FREQUENT_WAKING, LOW_DEEP_SLEEP, NOISY, SHORT_SLEEP, LOW_EFFICIENCY }

    data class Summary(val headline: Headline, val points: List<Point>)

    fun summarize(data: ReportContract.ReportData): Summary {
        val headline = when {
            data.sleepScore >= 85 -> Headline.GREAT
            data.sleepScore >= 70 -> Headline.GOOD
            data.sleepScore >= 50 -> Headline.FAIR
            else -> Headline.POOR
        }
        val points = SleepAdviceAnalyzer.analyze(data)
            .sortedByDescending { severityRank(it.severity) }
            .mapNotNull { pointFor(it.code) }
            .distinct()
            .take(MAX_POINTS)
        return Summary(headline, points)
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
}
