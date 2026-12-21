package com.somniwave.app.util

import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.enum_.SleepStageType
import com.somniwave.app.testing.TestModels
import com.somniwave.app.util.SleepSessionUtil.toReportData
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NoiseAwakeningCorrelatorTest {

    // 23:00 입면 대기(AWAKE 10분) → 23:10 LIGHT 50분 → 00:00 AWAKE 10분 → 00:10 DEEP 50분 (총 2시간)
    private val timeline = listOf(
        TestModels.stage(SleepStageType.AWAKE, LocalDateTime(2026, 11, 21, 23, 0), 10),
        TestModels.stage(SleepStageType.LIGHT, LocalDateTime(2026, 11, 21, 23, 10), 50),
        TestModels.stage(SleepStageType.AWAKE, LocalDateTime(2026, 11, 22, 0, 0), 10),
        TestModels.stage(SleepStageType.DEEP, LocalDateTime(2026, 11, 22, 0, 10), 50),
    )

    /** 소음 기록 [values]를 2시간 측정 구간에 균등하게 펼친 리포트. */
    private fun report(values: List<Float>) = TestModels.session(stageTimeline = timeline).toReportData().copy(
        environmentHistory = values.map { EnvironmentFeature.Snapshot(noise = it) },
    )

    @Test
    fun `각성 직전 10분 안의 소음 스파이크를 그 각성과 짝짓는다`() {
        // 13개 기록 → 10분 간격(00, 10, ... 120분). 인덱스 6(=60분, 00:00)이 두 번째 AWAKE 시작 시각.
        val noise = MutableList(13) { 30f }.apply { this[5] = 52f; this[6] = 48f }

        val matches = NoiseAwakeningCorrelator.findMatches(report(noise))

        assertEquals(1, matches.size)
        assertEquals(52f, matches.single().noiseDb, "같은 각성 구간에서는 가장 큰 스파이크 하나만 고른다")
        assertEquals(LocalDateTime(2026, 11, 22, 0, 0), matches.single().awakeStage.startTime)
    }

    @Test
    fun `입면 전 AWAKE는 각성으로 치지 않는다`() {
        val noise = MutableList(13) { 30f }.apply { this[0] = 70f }

        assertTrue(NoiseAwakeningCorrelator.findMatches(report(noise)).isEmpty())
    }

    @Test
    fun `밤새 일정하게 시끄러운 방에서는 배경과 비슷한 소음을 원인으로 보지 않는다`() {
        // 배경 50dB(선풍기 등) — 고정 45dB 기준이면 모든 각성이 "소음"이 됐다.
        val noise = MutableList(13) { 50f }.apply { this[5] = 55f }
        assertTrue(NoiseAwakeningCorrelator.findMatches(report(noise)).isEmpty())
        // 배경보다 10dB 이상 튄 소리는 여전히 잡는다.
        noise[5] = 62f
        assertEquals(62f, NoiseAwakeningCorrelator.findMatches(report(noise)).single().noiseDb)
    }

    @Test
    fun `스파이크 기준은 배경 중앙값 더하기 10dB 이고 하한은 42dB 다`() {
        assertEquals(42f, NoiseAwakeningCorrelator.spikeThresholdDb(report(List(13) { 28f })))
        assertEquals(60f, NoiseAwakeningCorrelator.spikeThresholdDb(report(List(13) { 50f })))
        assertEquals(NoiseAwakeningCorrelator.SPIKE_FLOOR_DB, NoiseAwakeningCorrelator.spikeThresholdDb(report(emptyList())))
    }

    @Test
    fun `기준 미만 소음이나 소음 기록이 없으면 짝이 없다`() {
        assertTrue(NoiseAwakeningCorrelator.findMatches(report(List(13) { 44f })).isEmpty())
        assertTrue(NoiseAwakeningCorrelator.findMatches(report(emptyList())).isEmpty())
    }
}
