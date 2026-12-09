package com.somniwave.app.domain.alarm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SmartWakeSignalTrackerTest {

    private fun tracker(base: EpochVitals): SmartWakeSignalTracker = SmartWakeSignalTracker().apply {
        repeat(SmartWakeSignalTracker.MIN_BASELINE_EPOCHS) { add(base) }
    }

    private val calm = EpochVitals(
        activity = 0.002f, heartRate = 60f, heartQuality = 0.5f,
        breathRegularity = 0.8f, breathQuality = 0.6f, lux = 0f,
    )

    @Test
    fun noBaselineMeansNoEvidence() {
        val e = SmartWakeSignalTracker().evidence(calm)
        assertEquals(0, e.available)
    }

    @Test
    fun calmEpochHasSignalsButNoEvidence() {
        val e = tracker(calm).evidence(calm)
        assertEquals(3, e.available) // 엎어 둔 폰(0 lux)은 밝기 신호가 없다
        assertEquals(0, e.positive)
    }

    @Test
    fun risingHeartMovementAndIrregularBreathCount() {
        val e = tracker(calm).evidence(calm.copy(activity = 0.02f, heartRate = 66f, breathRegularity = 0.5f))
        assertTrue(e.movementUp)
        assertTrue(e.heartUp)
        assertTrue(e.breathUnsettled)
    }

    @Test
    fun lowQualityHeartIsIgnored() {
        val e = tracker(calm).evidence(calm.copy(heartRate = 80f, heartQuality = 0.1f))
        assertFalse(e.heartUp)
        assertEquals(2, e.available)
    }

    @Test
    fun lightsOnCountsDouble() {
        val t = tracker(calm.copy(lux = 8f))
        val e = t.evidence(calm.copy(lux = 120f))
        assertTrue(e.lightsOn)
        assertEquals(2, e.positive)
    }

    @Test
    fun gradualDawnIsLightUp() {
        val t = tracker(calm.copy(lux = 8f))
        val e = t.evidence(calm.copy(lux = 20f))
        assertTrue(e.lightUp)
        assertFalse(e.lightsOn)
    }
}
