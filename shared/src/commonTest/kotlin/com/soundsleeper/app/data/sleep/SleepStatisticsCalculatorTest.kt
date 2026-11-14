package com.soundsleeper.app.data.sleep

import com.soundsleeper.app.domain.model.SleepSession
import com.soundsleeper.app.domain.model.SleepStage
import com.soundsleeper.app.enum_.SleepStageType
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

/** 리포트에 그대로 노출되는 수치라 경계값이 틀리면 사용자가 바로 알아챈다. */
class SleepStatisticsCalculatorTest {

    private val calculator = SleepStatisticsCalculator()

    private fun duration(
        awake: Double = 0.0,
        light: Double = 0.0,
        deep: Double = 0.0,
        rem: Double = 0.0,
        latency: Double = 0.0,
        target: Double = 480.0,
    ) = SleepSession.Duration(
        awakeMinutes = awake,
        lightMinutes = light,
        deepMinutes = deep,
        remMinutes = rem,
        targetMinutes = target,
        sleepLatencyMinutes = latency,
    )

    private val baseStart = LocalDateTime(2024, 1, 1, 23, 0)

    private fun stage(type: SleepStageType, minutes: Int) = SleepStage(
        sessionId = "test-session",
        type = type,
        startTime = baseStart,
        duration = minutes.minutes,
    )

    @Test
    fun `깨어 있던 시간이 없으면 효율 100`() {
        val efficiency = calculator.calculateSleepEfficiency(
            duration(light = 240.0, deep = 90.0, rem = 90.0)
        )
        assertEquals(100, efficiency)
    }

    @Test
    fun `입면 잠복기도 침대에 있던 시간에 포함된다`() {
        // 잠든 360분 + 깬 20분 + 잠들기까지 20분 = 400분 중 360분 → 90%
        val efficiency = calculator.calculateSleepEfficiency(
            duration(light = 240.0, deep = 60.0, rem = 60.0, awake = 20.0, latency = 20.0)
        )
        assertEquals(90, efficiency)
    }

    @Test
    fun `타임라인이 비면 0을 돌려주고 0으로 나누지 않는다`() {
        assertEquals(0, calculator.calculateSleepEfficiency(duration()))
    }

    @Test
    fun `효율은 0에서 100 사이로 묶인다`() {
        val efficiency = calculator.calculateSleepEfficiency(
            duration(light = 100.0, awake = -50.0)
        )
        assertEquals(true, efficiency in 0..100)
    }

    @Test
    fun `선두 AWAKE는 입면 잠복기로, 그 뒤 AWAKE는 awakeMinutes로 분리된다`() {
        val timeline = listOf(
            stage(SleepStageType.AWAKE, 15), // 입면 잠복기
            stage(SleepStageType.LIGHT, 100),
            stage(SleepStageType.AWAKE, 10), // 입면 이후 각성
            stage(SleepStageType.DEEP, 60),
            stage(SleepStageType.REM, 30),
        )

        val result = calculator.calculateDuration(timeline)

        assertEquals(15.0, result.sleepLatencyMinutes)
        assertEquals(10.0, result.awakeMinutes)
        assertEquals(100.0, result.lightMinutes)
        assertEquals(60.0, result.deepMinutes)
        assertEquals(30.0, result.remMinutes)
    }

    @Test
    fun `calculateStagesDistribution은 체류 시간을 비율로 바꾼다`() {
        val distribution = calculator.calculateStagesDistribution(
            duration(light = 60.0, deep = 20.0, rem = 20.0)
        )

        assertEquals(0.6f, distribution[SleepStageType.LIGHT])
        assertEquals(0.2f, distribution[SleepStageType.DEEP])
        assertEquals(0.2f, distribution[SleepStageType.REM])
    }

    @Test
    fun `calculateStagesDistribution은 전체 시간이 0이면 빈 맵을 돌려준다`() {
        assertEquals(emptyMap(), calculator.calculateStagesDistribution(duration()))
    }

    @Test
    fun `countWakeEpisodes는 입면 이후의 AWAKE 구간 개수만 센다`() {
        val timeline = listOf(
            stage(SleepStageType.AWAKE, 15), // 입면 잠복기 - 세지 않음
            stage(SleepStageType.LIGHT, 100),
            stage(SleepStageType.AWAKE, 5), // 1번째 각성
            stage(SleepStageType.DEEP, 60),
            stage(SleepStageType.AWAKE, 3), // 2번째 각성
            stage(SleepStageType.REM, 30),
        )

        assertEquals(2, calculator.countWakeEpisodes(timeline))
    }

    @Test
    fun `countWakeEpisodes는 입면 전이면 0을 돌려준다`() {
        val timeline = listOf(stage(SleepStageType.AWAKE, 15))
        assertEquals(0, calculator.countWakeEpisodes(timeline))
    }
}
