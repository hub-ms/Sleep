package com.somniwave.app.domain.alarm

import com.somniwave.app.enum_.PredictionStageType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CompositeSmartWakeTest {

    private val end = 8 * 3_600_000L
    private val start = 0L
    private val range = 30
    /** 창 한가운데(기상 15분 전) — 창 끝 대체 규칙에 걸리지 않는다. */
    private val mid = end - 15 * 60_000L

    private fun decide(stage: PredictionStageType, evidence: WakeEvidence, now: Long = mid) =
        decideCompositeSmartWake(now, start, end, true, range, stage, false, evidence)

    @Test
    fun noSignalsFallsBackToStageOnly() {
        assertTrue(decide(PredictionStageType.N2, WakeEvidence()).fire)
        assertFalse(decide(PredictionStageType.N3, WakeEvidence()).fire)
        assertFalse(decide(PredictionStageType.REM, WakeEvidence(movementUp = true, heartUp = true, available = 2)).fire)
    }

    @Test
    fun n2AloneIsNotEnoughWhenSignalsExist() {
        assertFalse(decide(PredictionStageType.N2, WakeEvidence(available = 3)).fire)
        assertTrue(decide(PredictionStageType.N2, WakeEvidence(heartUp = true, available = 3)).fire)
        assertTrue(decide(PredictionStageType.N2, WakeEvidence(movementUp = true, available = 1)).fire)
    }

    @Test
    fun awakeOrN1FiresWithoutExtraEvidence() {
        assertTrue(decide(PredictionStageType.AWAKE, WakeEvidence(available = 3)).fire)
        assertTrue(decide(PredictionStageType.N1, WakeEvidence(available = 3)).fire)
    }

    @Test
    fun nearWindowEndStageAloneIsEnough() {
        val now = end - 3 * 60_000L
        assertTrue(decide(PredictionStageType.N2, WakeEvidence(available = 3), now).fire)
    }

    @Test
    fun outsideWindowNeverFires() {
        val early = end - 60 * 60_000L
        assertFalse(decide(PredictionStageType.AWAKE, WakeEvidence(lightsOn = true, available = 1), early).fire)
    }

    @Test
    fun n2WithOnePositiveSignalFiresAndRecordsReason() {
        val d = decide(PredictionStageType.N2, WakeEvidence(movementUp = true, breathUnsettled = true, available = 2))
        assertTrue(d.fire)
        assertEquals("stage_n2_with_aux_signal", d.reason)
    }

    @Test
    fun measurementStartedAfterSmartWindowOpenedStillAllowsSmartDecision() {
        val lateStart = end - 20 * 60_000L
        val now = end - 10 * 60_000L
        val d = decideCompositeSmartWake(
            nowMillis = now,
            startMillis = lateStart,
            endMillis = end,
            enabled = true,
            rangeMinutes = range,
            stage = PredictionStageType.N1,
            isMock = false,
            evidence = WakeEvidence(),
        )
        assertTrue(d.fire)
        assertEquals("stage_n1", d.reason)
    }
}
