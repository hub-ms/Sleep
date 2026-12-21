package com.somniwave.app.util

/**
 * "오늘의 추천" — AI 수면조언 규칙엔진([SleepAdviceAnalyzer])이 낸 판정과 온보딩 설문 답을
 * 카탈로그 음원 추천에 연결한다.
 *
 * 다른 사용자 평점이 아니라 본인의 실측 데이터·답변에서 추천이 나온다는 게 차별점이다.
 *
 * 🐛 버그 수정: 예전 매핑은 "rain", "wave" 같은 옛 음원 이름을 쓰고 있었는데 카탈로그가
 * "interior_rain_window", "ocean_waves_punta_allen" 같은 이름으로 바뀌면서 하나도 맞지 않아, 홈의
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
            listOf("interior_rain_window", "ocean_waves_punta_allen", "winter_window_wind", "tent_rain"),
        SleepAdviceAnalyzer.FindingCode.NOISE_CAUSED_AWAKENING to
            listOf("interior_rain_window", "ocean_waves_punta_allen", "winter_window_wind", "forest_drop_rain"),
        SleepAdviceAnalyzer.FindingCode.FREQUENT_AWAKENING to
            listOf("crackling_fire", "tent_rain", "kervijen_creek", "cat_purring_grooming"),
        SleepAdviceAnalyzer.FindingCode.LONG_SLEEP_LATENCY to
            listOf("sleeper_train_cabin", "bach_goldberg_aria", "satie_gymnopedie_no1", "swan_saint_saens"),
        SleepAdviceAnalyzer.FindingCode.LATENCY_WORSENING_TREND to
            listOf("sleeper_train_cabin", "bach_goldberg_aria", "satie_gymnopedie_no1"),
        SleepAdviceAnalyzer.FindingCode.WEEKDAY_PATTERN_LATENCY to
            listOf("air_purifier_hum", "bach_goldberg_aria", "satie_gymnopedie_no1"),
        SleepAdviceAnalyzer.FindingCode.LOW_SLEEP_EFFICIENCY to
            listOf("ocean_waves_punta_allen", "kervijen_creek", "lake_shore_ambience"),
        SleepAdviceAnalyzer.FindingCode.EFFICIENCY_BELOW_PERSONAL_BASELINE to
            listOf("ocean_waves_punta_allen", "kervijen_creek", "lake_shore_ambience"),
        SleepAdviceAnalyzer.FindingCode.SHORT_TOTAL_SLEEP to
            listOf("sleeper_train_cabin", "bach_goldberg_aria", "beethoven_moonlight_sonata"),
        SleepAdviceAnalyzer.FindingCode.LOW_DEEP_SLEEP to
            listOf("ocean_waves_punta_allen", "underwater_bubbles", "beethoven_moonlight_sonata"),
        SleepAdviceAnalyzer.FindingCode.GOOD_NIGHT to
            listOf("sleeper_train_cabin", "ocean_waves_punta_allen", "amazon_jungle_night"),
        // INSUFFICIENT_DATA 와 WEEKEND_BEDTIME_DRIFT 는 음원으로 권할 수 없어 매핑하지 않는다.
    )

    /**
     * 온보딩 설문 답(보기 key) → 어울리는 트랙. 기록이 아직 없는 첫날에도 추천이 비지 않게 하고,
     * 기록이 쌓인 뒤에는 판정 기반 추천 뒤에 붙어 "평소 고민"을 함께 반영한다.
     */
    private val surveyRecommendations: Map<String, List<String>> = mapOf(
        "sleep_latency" to listOf("sleeper_train_cabin", "bach_goldberg_aria", "satie_gymnopedie_no1"),
        "frequent_waking" to listOf("crackling_fire", "kervijen_creek", "interior_rain_window"),
        "tired_on_waking" to listOf("ocean_waves_punta_allen", "underwater_bubbles"),
        "noise_sensitive" to listOf("interior_rain_window", "kervijen_creek", "tent_rain"),
        "snoring" to listOf("winter_window_wind", "ocean_waves_punta_allen"),
        "deeper_sleep" to listOf("ocean_waves_punta_allen", "beethoven_moonlight_sonata"),
        "refreshed_waking" to listOf("sleeper_train_cabin", "lake_shore_ambience"),
        "faster_sleep_onset" to listOf("air_purifier_hum", "bach_goldberg_aria"),
        "regular_rhythm" to listOf("sleeper_train_cabin", "bach_goldberg_aria"),
        "phone_before_sleep" to listOf("ocean_waves_punta_allen", "tent_rain"),
        "read_before_sleep" to listOf("sleeper_train_cabin", "satie_gymnopedie_no1"),
        "music_before_sleep" to listOf("air_purifier_hum", "lake_shore_ambience"),
        "work_before_sleep" to listOf("bach_goldberg_aria", "satie_gymnopedie_no1"),
        "relax_before_sleep" to listOf("ocean_waves_punta_allen", "kervijen_creek"),
        "reduce_snoring" to listOf("winter_window_wind", "crackling_fire"),
    )

    /** 설문 답이 없을 때(설문 건너뜀 + 기록 없음)의 기본 추천. 모두 무료 트랙. */
    private val defaultRecommendations = listOf("interior_rain_window", "ocean_waves_punta_allen", "sleeper_train_cabin")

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
