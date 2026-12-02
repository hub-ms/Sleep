package com.soundsleeper.app.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** [MusicRecommendationRules] 테스트. */
class MusicRecommendationRulesTest {

    /**
     * 실제 카탈로그 음원 이름(androidMain DatabaseHolder.seedMusic 과 같아야 한다).
     * 예전에 규칙이 옛 이름("rain", "wave")을 써서 추천이 늘 비어 있던 회귀를 막는다 —
     * 카탈로그가 바뀌면 이 목록도 함께 바꿔야 테스트가 통과한다.
     */
    private val catalog = setOf(
        "bach_aria_melody", "sleeper_train_cabin", "flowing_brook_stream", "winter_night_wind",
        "crackling_campfire", "tent_rain_camping", "harp_piano_waltz", "rolling_ocean_waves",
        "saint_saens_the_swan", "synth_piano_ambient", "bamboo_forest_drizzle", "dawn_lake_water",
        "snow_footsteps", "cat_purring_soft", "gentle_harp_melody", "cosmic_space_ambient",
        "tropical_rainforest_night", "thunder_and_rain", "roof_rain_sound", "chopin_nocturne",
        "late_night_quiet_cafe", "antique_clock_ticking", "satie_gymnopedie_no1", "brahms_lullaby",
        // Pond5 추가 16종(전부 프리미엄)
        "desert_sand_wind", "glacier_ice_resonance", "dry_reed_rustle", "night_owl_hooting",
        "dawn_airplane_cabin", "deep_sea_hull_hum", "quiet_library_room", "distant_harbor_horn",
        "soft_electric_fan", "pen_writing_paper", "slow_heartbeat", "handpan_meditation",
        "harmonium_lullaby", "gentle_space_drone", "nylon_guitar_solo", "crystal_glass_resonance",
    )
    private val freeTracks = setOf(
        "bach_aria_melody", "sleeper_train_cabin", "flowing_brook_stream", "winter_night_wind",
        "crackling_campfire", "tent_rain_camping", "harp_piano_waltz", "rolling_ocean_waves",
    )

    @Test
    fun `규칙이 언급하는 모든 트랙은 카탈로그에 있다`() {
        val unknown = MusicRecommendationRules.allReferencedNames - catalog
        assertTrue(unknown.isEmpty(), "카탈로그에 없는 추천 트랙: $unknown")
    }

    @Test
    fun `판정별 추천은 무료 트랙으로 시작한다`() {
        SleepAdviceAnalyzer.FindingCode.entries.forEach { code ->
            val names = MusicRecommendationRules.musicNamesFor(listOf(code))
            if (names.isNotEmpty()) assertTrue(names.first() in freeTracks, "$code 의 첫 추천이 프리미엄: ${names.first()}")
        }
    }

    @Test
    fun `의도적으로 매핑이 없는 코드는 빈 목록을 돌려준다`() {
        assertEquals(
            emptyList(),
            MusicRecommendationRules.musicNamesFor(listOf(SleepAdviceAnalyzer.FindingCode.INSUFFICIENT_DATA))
        )
        assertEquals(
            emptyList(),
            MusicRecommendationRules.musicNamesFor(listOf(SleepAdviceAnalyzer.FindingCode.WEEKEND_BEDTIME_DRIFT))
        )
    }

    @Test
    fun `여러 코드의 추천을 입력 순서대로 이어붙이되 중복은 제거한다`() {
        val names = MusicRecommendationRules.musicNamesFor(
            listOf(SleepAdviceAnalyzer.FindingCode.NOISY_ENVIRONMENT, SleepAdviceAnalyzer.FindingCode.GOOD_NIGHT)
        )
        assertEquals(names.distinct(), names)
        assertEquals("tent_rain_camping", names.first())
    }

    @Test
    fun `기록이 없으면 설문 기반 추천을 쓴다`() {
        val names = MusicRecommendationRules.personalized(emptyList(), setOf("sleep_latency"))
        assertEquals("harp_piano_waltz", names.first())
    }

    @Test
    fun `판정 기반 추천이 설문 기반보다 앞선다`() {
        val names = MusicRecommendationRules.personalized(
            listOf(SleepAdviceAnalyzer.FindingCode.LOW_DEEP_SLEEP), setOf("sleep_latency")
        )
        assertEquals("rolling_ocean_waves", names.first())
        assertTrue("harp_piano_waltz" in names)
    }

    @Test
    fun `설문도 기록도 없으면 기본 추천을 돌려준다`() {
        val names = MusicRecommendationRules.personalized(emptyList(), emptySet())
        assertTrue(names.isNotEmpty())
        assertTrue(names.all { it in freeTracks })
    }

    @Test
    fun `추천 개수는 limit 을 넘지 않는다`() {
        val names = MusicRecommendationRules.personalized(
            SleepAdviceAnalyzer.FindingCode.entries, setOf("sleep_latency", "frequent_waking"), limit = 6
        )
        assertEquals(6, names.size)
    }
}
