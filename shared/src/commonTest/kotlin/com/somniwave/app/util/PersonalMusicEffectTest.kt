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
}
