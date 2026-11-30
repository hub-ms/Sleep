package com.soundsleeper.app.util

/**
 * "오늘의 추천" — AI 수면조언 규칙엔진([SleepAdviceAnalyzer])이 낸 판정과 온보딩 설문 답을
 * 카탈로그 음원 추천에 연결한다.
 *
 * 다른 사용자 평점이 아니라 본인의 실측 데이터·답변에서 추천이 나온다는 게 차별점이다.
 *
 * 🐛 버그 수정: 예전 매핑은 "rain", "wave" 같은 옛 음원 이름을 쓰고 있었는데 카탈로그가
 * "roof_rain_sound", "rolling_ocean_waves" 같은 이름으로 바뀌면서 하나도 맞지 않아, 홈의
 * "오늘의 추천" 섹션이 늘 비어 있었다. 실제 카탈로그(DatabaseHolder.seedMusic) 이름으로 맞추고,
 * 테스트가 카탈로그 이름 목록과 대조해 같은 일이 다시 생기지 않게 한다.
 *
 * 각 목록은 무료 트랙을 앞에 둔다 — 무료 사용자도 추천을 바로 들어 볼 수 있게.
 *
 * 매핑 기준: 소음/자주 깸 → 지속적인 백색소음류로 덮는 트랙, 잠들기 어려움 → 이완 유도
 * 멜로디, 얕은 잠 → 더 몰입감 있는 앰비언트 트랙. 의학적 효능을 단정하지 않는다 — 어디까지나
 * "이 문제엔 이 계열이 어울린다"는 UX 큐레이션이다.
 */
object MusicRecommendationRules {
    private val recommendations: Map<SleepAdviceAnalyzer.FindingCode, List<String>> = mapOf(
        SleepAdviceAnalyzer.FindingCode.NOISY_ENVIRONMENT to
            listOf("tent_rain_camping", "rolling_ocean_waves", "winter_night_wind", "roof_rain_sound"),
        SleepAdviceAnalyzer.FindingCode.NOISE_CAUSED_AWAKENING to
            listOf("tent_rain_camping", "rolling_ocean_waves", "winter_night_wind", "thunder_and_rain"),
        SleepAdviceAnalyzer.FindingCode.FREQUENT_AWAKENING to
            listOf("tent_rain_camping", "crackling_campfire", "flowing_brook_stream", "cat_purring_soft"),
        SleepAdviceAnalyzer.FindingCode.LONG_SLEEP_LATENCY to
            listOf("harp_piano_waltz", "bach_aria_melody", "satie_gymnopedie_no1", "brahms_lullaby"),
        SleepAdviceAnalyzer.FindingCode.LATENCY_WORSENING_TREND to
            listOf("harp_piano_waltz", "bach_aria_melody", "gentle_harp_melody"),
        SleepAdviceAnalyzer.FindingCode.WEEKDAY_PATTERN_LATENCY to
            listOf("bach_aria_melody", "harp_piano_waltz", "satie_gymnopedie_no1"),
        SleepAdviceAnalyzer.FindingCode.LOW_SLEEP_EFFICIENCY to
            listOf("flowing_brook_stream", "harp_piano_waltz", "dawn_lake_water"),
        SleepAdviceAnalyzer.FindingCode.EFFICIENCY_BELOW_PERSONAL_BASELINE to
            listOf("flowing_brook_stream", "harp_piano_waltz", "dawn_lake_water"),
        SleepAdviceAnalyzer.FindingCode.SHORT_TOTAL_SLEEP to
            listOf("sleeper_train_cabin", "harp_piano_waltz", "brahms_lullaby"),
        SleepAdviceAnalyzer.FindingCode.LOW_DEEP_SLEEP to
            listOf("rolling_ocean_waves", "cosmic_space_ambient", "synth_piano_ambient"),
        // 고칠 점이 없는 밤도 "추천 없음"으로 비워두지 않는다 — 지금의 습관을 그대로
        // 유지하도록 가볍게 곁들이는 트랙.
        SleepAdviceAnalyzer.FindingCode.GOOD_NIGHT to
            listOf("sleeper_train_cabin", "rolling_ocean_waves", "bamboo_forest_drizzle"),
        // INSUFFICIENT_DATA 는 판정 자체가 불가능한 상태라 추천하지 않는다.
        // WEEKEND_BEDTIME_DRIFT 는 취침 "시각"의 습관 문제라 음원으로 고칠 일이 아니라 추천하지 않는다.
    )

    /**
     * 온보딩 설문 답(보기 key) → 어울리는 트랙. 기록이 아직 없는 첫날에도 추천이 비지 않게 하고,
     * 기록이 쌓인 뒤에는 판정 기반 추천 뒤에 붙어 "평소 고민"을 함께 반영한다.
     */
    private val surveyRecommendations: Map<String, List<String>> = mapOf(
        // sleep_concern
        "sleep_latency" to listOf("harp_piano_waltz", "bach_aria_melody", "satie_gymnopedie_no1"),
        "frequent_waking" to listOf("tent_rain_camping", "flowing_brook_stream", "roof_rain_sound"),
        "tired_on_waking" to listOf("rolling_ocean_waves", "cosmic_space_ambient"),
        // 작은 소리에 잘 깨는 사람에게는 주변 소음을 덮어 주는 고른 소리(빗소리·물소리)를 권한다.
        "noise_sensitive" to listOf("roof_rain_sound", "flowing_brook_stream", "tent_rain_camping"),
        // 예전 보기 key(설문 문구 개편 전 저장된 답). "뒤척여요"라는 뜻이었다.
        "snoring" to listOf("winter_night_wind", "rolling_ocean_waves"),
        // desired_change
        "deeper_sleep" to listOf("rolling_ocean_waves", "synth_piano_ambient"),
        "refreshed_waking" to listOf("sleeper_train_cabin", "dawn_lake_water"),
        "faster_sleep_onset" to listOf("harp_piano_waltz", "brahms_lullaby"),
        "regular_rhythm" to listOf("bach_aria_melody", "brahms_lullaby"),
        // 예전 보기 key(설문 문구 개편 전 저장된 답).
        "reduce_snoring" to listOf("winter_night_wind", "crackling_campfire"),
    )

    /** 설문 답이 없을 때(설문 건너뜀 + 기록 없음)의 기본 추천. 모두 무료 트랙. */
    private val defaultRecommendations = listOf("tent_rain_camping", "harp_piano_waltz", "rolling_ocean_waves")

    /** 오늘의 판정 코드들로부터 추천 musicName 목록을 만든다. 심각도 순으로 들어온 순서를 유지한다. */
    fun musicNamesFor(findingCodes: List<SleepAdviceAnalyzer.FindingCode>): List<String> =
        findingCodes.flatMap { recommendations[it].orEmpty() }.distinct()

    /** 설문 답(보기 key 집합)으로부터 추천 musicName 목록. */
    fun musicNamesForSurvey(answerKeys: Collection<String>): List<String> =
        answerKeys.flatMap { surveyRecommendations[it].orEmpty() }.distinct()

    /**
     * 홈 "오늘의 추천" 최종 목록: 전날 판정 기반 → 설문 기반 → 기본값 순으로 이어 붙여
     * 중복을 빼고 [limit]개까지. 판정이 없으면(기록 없음) 설문 기반만, 그것도 없으면 기본값.
     */
    fun personalized(
        findingCodes: List<SleepAdviceAnalyzer.FindingCode>,
        surveyAnswerKeys: Collection<String>,
        limit: Int = 6,
        /** 내 기록에서 실제로 잘 들었던 음원("내 음원 효과") — 가장 강한 근거라 맨 앞에 둔다. */
        provenFirst: List<String> = emptyList(),
    ): List<String> =
        (provenFirst + musicNamesFor(findingCodes) + musicNamesForSurvey(surveyAnswerKeys) + defaultRecommendations)
            .distinct()
            .take(limit)

    /** 테스트가 카탈로그와 대조하는 데 쓰는, 이 규칙이 언급하는 모든 트랙 이름. */
    internal val allReferencedNames: Set<String>
        get() = (recommendations.values.flatten() + surveyRecommendations.values.flatten() + defaultRecommendations).toSet()
}
