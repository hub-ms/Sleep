package com.somniwave.app.domain.model

import com.somniwave.app.enum_.PredictionStageType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BrainwaveToneProfileTest {
    @Test
    fun eachSleepStageMapsToItsConfiguredBeatBand() {
        assertEquals(10.0f, BrainwaveToneProfile.forStage(PredictionStageType.AWAKE).beatFrequencyHz)
        assertEquals(7.0f, BrainwaveToneProfile.forStage(PredictionStageType.N1).beatFrequencyHz)
        assertEquals(5.5f, BrainwaveToneProfile.forStage(PredictionStageType.N2).beatFrequencyHz)
        assertEquals(6.5f, BrainwaveToneProfile.forStage(PredictionStageType.REM).beatFrequencyHz)
        assertEquals(2.5f, BrainwaveToneProfile.forStage(PredictionStageType.N3).beatFrequencyHz)
    }

    @Test
    fun stageProfilesUseDifferentButLimitedOutputLevels() {
        val levels = PredictionStageType.entries.map { BrainwaveToneProfile.forStage(it).outputLevel }
        assertTrue(levels.distinct().size > 1)
        levels.forEach { assertTrue(it in 0f..BrainwaveToneProfile.MAX_OUTPUT_LEVEL) }
    }
}
