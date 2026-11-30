package com.soundsleeper.app.ui.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OnboardingDiagnosisTest {

    @Test
    fun `대표 유형은 고민 보기 순서로 정한다`() {
        val d = OnboardingDiagnosis.from(
            mapOf("sleep_concern" to setOf("tired_on_waking", "frequent_waking"))
        )
        assertEquals(DiagnosisType.MAINTENANCE, d.type)
        assertEquals(listOf(DiagnosisConcern.FREQUENT_WAKING, DiagnosisConcern.TIRED_ON_WAKING), d.concerns)
    }

    @Test
    fun `고민이 없으면 균형형`() {
        val d = OnboardingDiagnosis.from(emptyMap())
        assertEquals(DiagnosisType.BALANCED, d.type)
        assertTrue(d.concerns.isEmpty())
        assertTrue(d.recommendedMusic.isEmpty())
    }

    @Test
    fun `추천 음원은 바라는 변화를 먼저 반영하고 3개까지`() {
        val d = OnboardingDiagnosis.from(
            mapOf(
                "sleep_concern" to setOf("sleep_latency", "noise_sensitive"),
                "sleep_goal" to setOf("7_8h"),
                "desired_change" to setOf("faster_sleep_onset"),
            )
        )
        assertEquals("7_8h", d.sleepGoalKey)
        assertEquals("faster_sleep_onset", d.desiredChangeKey)
        assertEquals(OnboardingDiagnosis.MAX_RECOMMENDED_MUSIC, d.recommendedMusic.size)
        assertEquals("harp_piano_waltz", d.recommendedMusic.first())
    }
}
