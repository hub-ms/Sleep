package com.soundsleeper.app.domain.brainwave

import com.soundsleeper.app.domain.brainwave.AdaptiveBrainwaveSelector.Band
import com.soundsleeper.app.domain.brainwave.AdaptiveBrainwaveSelector.Profile
import com.soundsleeper.app.enum_.PredictionStageType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AdaptiveBrainwaveSelectorTest {

    @Test
    fun `측정 시작 직후에는 알파에서 시작한다`() {
        val t = AdaptiveBrainwaveSelector.select(null, 0)
        assertEquals(AdaptiveBrainwaveSelector.ALPHA_HZ, t.beatHz)
        assertEquals(Band.ALPHA, t.band)
    }

    @Test
    fun `입면 구간 동안 비트가 점점 낮아진다`() {
        val early = AdaptiveBrainwaveSelector.select(PredictionStageType.AWAKE, 5).beatHz
        val late = AdaptiveBrainwaveSelector.select(PredictionStageType.AWAKE, 15).beatHz
        assertTrue(late < early)
    }

    @Test
    fun `입면 구간이 지나도 깨어 있으면 세타로 받친다`() {
        val t = AdaptiveBrainwaveSelector.select(PredictionStageType.AWAKE, 120)
        assertEquals(AdaptiveBrainwaveSelector.THETA_HZ, t.beatHz)
        assertEquals(Band.THETA, t.band)
    }

    @Test
    fun `잠들기 어려운 사용자는 입면 구간이 더 길다`() {
        val normal = AdaptiveBrainwaveSelector.select(PredictionStageType.AWAKE, 25)
        val concern = AdaptiveBrainwaveSelector.select(PredictionStageType.AWAKE, 25, Profile(hasSleepOnsetConcern = true))
        assertEquals(AdaptiveBrainwaveSelector.THETA_HZ, normal.beatHz)
        assertTrue(concern.beatHz > AdaptiveBrainwaveSelector.THETA_HZ)
    }

    @Test
    fun `깊은 잠에서는 델타, 깊은 잠을 원하면 더 낮은 델타`() {
        assertEquals(AdaptiveBrainwaveSelector.DELTA_HZ, AdaptiveBrainwaveSelector.select(PredictionStageType.N3, 60).beatHz)
        assertEquals(
            AdaptiveBrainwaveSelector.DEEP_DELTA_HZ,
            AdaptiveBrainwaveSelector.select(PredictionStageType.N3, 60, Profile(wantsDeeperSleep = true)).beatHz,
        )
    }

    @Test
    fun `설문 답으로 성향을 만든다`() {
        val p = AdaptiveBrainwaveSelector.profileFromSurvey(setOf("sleep_latency", "deeper_sleep"))
        assertTrue(p.hasSleepOnsetConcern)
        assertTrue(p.wantsDeeperSleep)
    }
}
