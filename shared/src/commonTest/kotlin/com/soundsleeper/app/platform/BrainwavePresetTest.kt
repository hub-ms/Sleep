package com.soundsleeper.app.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BrainwavePresetTest {

    @Test
    fun `fromMusicName maps all 10 brainwave presets correctly`() {
        val presetNames = listOf(
            "delta", "theta", "alpha", "binaural", "gamma",
            "low_delta", "high_theta", "low_alpha", "high_alpha", "smr"
        )

        presetNames.forEach { name ->
            val preset = BrainwavePreset.fromMusicName(name)
            assertNotNull(preset, "Preset should not be null for name: $name")
        }
    }

    @Test
    fun `fromMusicName returns null for unknown music names`() {
        assertNull(BrainwavePreset.fromMusicName("unknown_track"))
        assertNull(BrainwavePreset.fromMusicName("rain"))
        assertNull(BrainwavePreset.fromMusicName(""))
    }

    @Test
    fun `preset frequency values match specification`() {
        assertEquals(136f, BrainwavePreset.DELTA.carrierHz)
        assertEquals(2f, BrainwavePreset.DELTA.beatHz)

        assertEquals(136f, BrainwavePreset.THETA.carrierHz)
        assertEquals(6f, BrainwavePreset.THETA.beatHz)

        assertEquals(136f, BrainwavePreset.ALPHA.carrierHz)
        assertEquals(10f, BrainwavePreset.ALPHA.beatHz)

        assertEquals(200f, BrainwavePreset.BINAURAL.carrierHz)
        assertEquals(4f, BrainwavePreset.BINAURAL.beatHz)

        assertEquals(200f, BrainwavePreset.GAMMA.carrierHz)
        assertEquals(40f, BrainwavePreset.GAMMA.beatHz)

        assertEquals(200f, BrainwavePreset.SMR.carrierHz)
        assertEquals(14f, BrainwavePreset.SMR.beatHz)
    }
}
