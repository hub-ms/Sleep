package com.soundsleeper.app.util

/**
 * "오늘의 추천" — AI 수면조언 규칙엔진([SleepAdviceAnalyzer])이 낸 판정을 음원 추천에 연결한다.
 *
 * 다른 사용자 평점이 아니라 본인의 실측 데이터에서 추천이 나온다는 게 차별점이다. 신규
 * 음원 없이 기존 카탈로그(NATURE/AMBIENT)만으로 동작하도록, 지금 있는 트랙만 매핑한다.
 *
 * 매핑 기준: 소음/자주 깸 → 지속적인 백색소음류로 덮는 트랙, 잠들기 어려움 → 이완 유도
 * 트랙, 얕은 잠 → 더 몰입감 있는 앰비언트 트랙. 의학적 효능을 단정하지 않는다 — 어디까지나
 * "이 문제엔 이 계열이 어울린다"는 UX 큐레이션이다.
 */
object MusicRecommendationRules {
    private val recommendations: Map<SleepAdviceAnalyzer.FindingCode, List<String>> = mapOf(
        SleepAdviceAnalyzer.FindingCode.NOISY_ENVIRONMENT to listOf("rain", "wave", "wind"),
        SleepAdviceAnalyzer.FindingCode.NOISE_CAUSED_AWAKENING to listOf("rain", "wave", "wind"),
        SleepAdviceAnalyzer.FindingCode.FREQUENT_AWAKENING to listOf("rain", "campfire", "underwater"),
        SleepAdviceAnalyzer.FindingCode.LONG_SLEEP_LATENCY to listOf("meditation", "piano"),
        SleepAdviceAnalyzer.FindingCode.LATENCY_WORSENING_TREND to listOf("meditation", "piano"),
        SleepAdviceAnalyzer.FindingCode.WEEKDAY_PATTERN_LATENCY to listOf("meditation", "piano"),
        SleepAdviceAnalyzer.FindingCode.LOW_SLEEP_EFFICIENCY to listOf("relaxation", "meditation"),
        SleepAdviceAnalyzer.FindingCode.EFFICIENCY_BELOW_PERSONAL_BASELINE to listOf("relaxation", "meditation"),
        SleepAdviceAnalyzer.FindingCode.SHORT_TOTAL_SLEEP to listOf("piano", "relaxation"),
        SleepAdviceAnalyzer.FindingCode.LOW_DEEP_SLEEP to listOf("space", "underwater"),
        // 고칠 점이 없는 밤도 "추천 없음"으로 비워두지 않는다 — 지금의 습관을 그대로
        // 유지하도록 가볍게 곁들이는 트랙(아직 다른 코드에 쓰이지 않은 cricket 포함).
        SleepAdviceAnalyzer.FindingCode.GOOD_NIGHT to listOf("cricket", "wave"),
        // INSUFFICIENT_DATA 는 판정 자체가 불가능한 상태라 추천하지 않는다.
        // WEEKEND_BEDTIME_DRIFT 는 취침 "시각"의 습관 문제라 음원으로 고칠 일이 아니라 추천하지 않는다.
    )

    /** 오늘의 판정 코드들로부터 추천 musicName 목록을 만든다. 심각도 순으로 들어온 순서를 유지한다. */
    fun musicNamesFor(findingCodes: List<SleepAdviceAnalyzer.FindingCode>): List<String> =
        findingCodes.flatMap { recommendations[it].orEmpty() }.distinct()
}
