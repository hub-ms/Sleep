package com.somniwave.app.ui.onboarding

import com.somniwave.app.util.MusicRecommendationRules

/**
 * 온보딩 설문 답으로 만드는 "맞춤 진단 결과". 의학적 진단이 아니라 답을 정리해 보여 주는 참고용이다.
 *
 * 순수 함수라 화면 없이 테스트한다. 문구는 [DiagnosisConcern]·[DiagnosisType] 별로 화면에서 고른다.
 */
data class OnboardingDiagnosis(
    /** 대표 유형. 고민을 하나도 고르지 않았으면 [DiagnosisType.BALANCED]. */
    val type: DiagnosisType,
    /** 고른 고민들(대표 유형 순서가 먼저). 결과 카드 하나씩 그린다. */
    val concerns: List<DiagnosisConcern>,
    /** 목표 수면 시간 보기 key(under_6h 등). 답하지 않았으면 null. */
    val sleepGoalKey: String?,
    /** 목표 수면 시간(분 단위, 실제 피커 값). */
    val targetSleepMinutes: Int?,
    /** 바라는 변화 보기 key(faster_sleep_onset 등). 답하지 않았으면 null. */
    val desiredChangeKey: String?,
    /** 잠들기 직전 행동(복수 선택). */
    val preSleepBehaviorKeys: List<String>,
    /** 목표 기상 시각(HH:mm). */
    val targetWakeTime: String?,
    /** 답에 맞춘 추천 음원 musicName(최대 [MAX_RECOMMENDED_MUSIC]개). */
    val recommendedMusic: List<String>,
) {
    companion object {
        const val MAX_RECOMMENDED_MUSIC = 3

        /** 설문 답(문항 key → 고른 보기 key 집합)으로 결과를 만든다. */
        fun from(answers: Map<String, Set<String>>): OnboardingDiagnosis {
            val concernKeys = answers["sleep_concern"].orEmpty()
            // 보기 순서가 곧 대표 유형 우선순위다(입면 → 유지 → 소음 → 개운함).
            val concerns = DiagnosisConcern.entries.filter { it.key in concernKeys }
            val type = concerns.firstOrNull()?.type ?: DiagnosisType.BALANCED
            val sleepGoal = answers["sleep_goal"]?.firstOrNull()
            val targetSleepMinutes = answers["sleep_goal_minutes"]?.firstOrNull()?.toIntOrNull()
            val desiredChange = answers["desired_change"]?.firstOrNull()
            val preSleepBehavior = answers["pre_sleep_behavior"].orEmpty().toList()
            val targetWakeTime = answers["target_wake_time"]?.firstOrNull()
            // 바라는 변화·잠들기 전 습관·고민 순으로 개인화 음악 규칙에 전달한다.
            val musicKeys = listOfNotNull(desiredChange) + preSleepBehavior + concerns.map { it.key }
            val music = MusicRecommendationRules.musicNamesForSurvey(musicKeys)
                .take(MAX_RECOMMENDED_MUSIC)
            return OnboardingDiagnosis(type, concerns, sleepGoal, targetSleepMinutes, desiredChange, preSleepBehavior, targetWakeTime, music)
        }
    }
}

/** 대표 수면 유형. */
enum class DiagnosisType { ONSET, MAINTENANCE, NOISE_SENSITIVE, QUALITY, BALANCED }

/** 설문 1번 문항의 고민 보기. [key] 는 저장된 보기 key 와 같다. 선언 순서가 대표 유형 우선순위다. */
enum class DiagnosisConcern(val key: String, val type: DiagnosisType) {
    SLEEP_LATENCY("sleep_latency", DiagnosisType.ONSET),
    FREQUENT_WAKING("frequent_waking", DiagnosisType.MAINTENANCE),
    NOISE_SENSITIVE("noise_sensitive", DiagnosisType.NOISE_SENSITIVE),
    TIRED_ON_WAKING("tired_on_waking", DiagnosisType.QUALITY),
}
