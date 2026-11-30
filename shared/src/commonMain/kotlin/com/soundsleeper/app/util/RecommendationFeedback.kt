package com.soundsleeper.app.util

import com.soundsleeper.app.ui.report.ReportContract

/**
 * "오늘의 추천"(홈 화면, [MusicRecommendationRules] 참고)이 실제로 효과가 있었는지 되짚는다.
 *
 * 전날 판정에서 추천된 트랙을 오늘 밤 정말로 들었다면, 오늘 밤 점수가 최근 평균과 비교해
 * 어땠는지 보여준다 — "다른 사용자 평점"이 아니라 "내가 그 추천을 따랐을 때 내게 어땠는가"라는
 * 1인용 피드백 루프라 경쟁 앱의 "추천"과 다르다. 추천을 듣지 않았거나 비교할 평균이 없으면
 * 보여줄 것이 없으므로 null.
 */
object RecommendationFeedback {
    /** 추천 곡을 들은 밤의 점수가 최근 평균과 비교해 몇 점 달랐는지. */
    data class Result(
        val musicName: String,
        /** 오늘 점수 - 최근 평균 점수(%p). 양수면 추천 트랙을 들은 밤이 평소보다 좋았다는 뜻. */
        val scoreDeltaVsRecentAverage: Int,
    )

    /** 오늘 밤 들은 곡이 전날 판정으로 추천된 곡이고 비교할 평균이 있으면 결과를, 아니면 null. */
    fun evaluate(
        today: ReportContract.ReportData,
        previousDay: ReportContract.ReportData?,
        recentAverage: ReportContract.ReportData?,
    ): Result? {
        val playedMusicName = today.playedMusicName ?: return null
        if (previousDay == null) return null

        val previousFindingCodes = SleepAdviceAnalyzer.analyze(previousDay).map { it.code }
        val recommendedNames = MusicRecommendationRules.musicNamesFor(previousFindingCodes)
        if (playedMusicName !in recommendedNames) return null

        val averageScore = recentAverage?.averageScore ?: return null
        return Result(
            musicName = playedMusicName,
            scoreDeltaVsRecentAverage = today.sleepScore - averageScore,
        )
    }
}
