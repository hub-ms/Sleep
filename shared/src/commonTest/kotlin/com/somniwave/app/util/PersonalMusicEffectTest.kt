package com.somniwave.app.util

import com.somniwave.app.util.PersonalMusicEffect.Night
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PersonalMusicEffectTest {

    @Test
    fun picksTracksAboveMyAverageSortedByDelta() {
        val nights = listOf(
            Night("rain", 90), Night("rain", 88),
            Night("waves", 82), Night("waves", 80),
            Night(null, 60), Night(null, 62), Night("piano", 50), Night("piano", 52),
        )
        val names = PersonalMusicEffect.helpfulTracks(nights).map { it.musicName }
        assertEquals(listOf("rain", "waves"), names)
    }

    @Test
    fun singleNightIsNotEnough() {
        val nights = listOf(Night("rain", 95), Night(null, 60), Night(null, 61))
        assertTrue(PersonalMusicEffect.helpfulTracks(nights).isEmpty())
    }

    @Test
    fun failedNightsAreIgnored() {
        val nights = listOf(Night("rain", 0), Night("rain", 0), Night(null, 70))
        assertTrue(PersonalMusicEffect.helpfulTracks(nights).isEmpty())
    }

    @Test
    fun smallDifferenceIsNoise() {
        val nights = listOf(Night("rain", 71), Night("rain", 71), Night(null, 70), Night(null, 70))
        assertTrue(PersonalMusicEffect.helpfulTracks(nights).isEmpty())
    }

    @Test
    fun frequentlyPlayedTrackIsComparedWithNightsWithoutIt() {
        // 6밤 중 4밤을 rain 으로 잤다. 전체 평균(포함)과 비교하면 +3.3 이었지만 안 들은 밤과 비교하면 +5.
        val nights = listOf(
            Night("rain", 75), Night("rain", 75), Night("rain", 75), Night("rain", 75),
            Night(null, 70), Night(null, 70),
        )
        val effect = PersonalMusicEffect.helpfulTracks(nights).single()
        assertEquals("rain", effect.musicName)
        assertEquals(5, effect.deltaVsAverage)
    }

    @Test
    fun needsEnoughNightsWithoutTheTrack() {
        val nights = listOf(Night("rain", 90), Night("rain", 90), Night(null, 60))
        assertTrue(PersonalMusicEffect.helpfulTracks(nights).isEmpty())
    }

    @Test
    fun effectReportsComparedNightCountsAndSmallSample() {
        val nights = listOf(
            PersonalMusicEffect.Night("rain", 90), PersonalMusicEffect.Night("rain", 88),
            PersonalMusicEffect.Night(null, 60), PersonalMusicEffect.Night(null, 62), PersonalMusicEffect.Night(null, 61),
        )
        val effect = PersonalMusicEffect.helpfulTracks(nights).single()
        kotlin.test.assertEquals(2, effect.nights)
        kotlin.test.assertEquals(3, effect.otherNights)
        kotlin.test.assertTrue(effect.isSmallSample)

        val many = nights + List(4) { PersonalMusicEffect.Night(null, 60) }
        kotlin.test.assertFalse(PersonalMusicEffect.helpfulTracks(many).single().isSmallSample)
    }
}
