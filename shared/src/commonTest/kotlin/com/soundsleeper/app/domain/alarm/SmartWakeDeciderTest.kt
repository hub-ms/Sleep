package com.soundsleeper.app.domain.alarm

import com.soundsleeper.app.enum_.PredictionStageType
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** [decideSmartWake] 경계 테스트. 잘못 울리면(너무 일찍/깊은 잠에서) 사용자가 바로 체감한다. */
class SmartWakeDeciderTest {

    private val minute = 60_000L
    private val start = 0L
    private val end = 8 * 60 * minute // 8시간 뒤 기상

    private fun decide(
        now: Long,
        stage: PredictionStageType? = PredictionStageType.N2,
        enabled: Boolean = true,
        range: Int = 30,
        isMock: Boolean = false,
        startAt: Long = start,
    ) = decideSmartWake(
        nowMillis = now,
        startMillis = startAt,
        endMillis = end,
        enabled = enabled,
        rangeMinutes = range,
        stage = stage,
        isMock = isMock,
    )

    @Test
    fun `창 안에서 얕은 단계면 깨운다`() {
        assertTrue(decide(end - 10 * minute, PredictionStageType.N1))
        assertTrue(decide(end - 10 * minute, PredictionStageType.N2))
        assertTrue(decide(end - 10 * minute, PredictionStageType.AWAKE))
    }

    @Test
    fun `깊은 잠과 REM 에서는 깨우지 않는다`() {
        assertFalse(decide(end - 10 * minute, PredictionStageType.N3))
        assertFalse(decide(end - 10 * minute, PredictionStageType.REM))
        assertFalse(decide(end - 10 * minute, null))
    }

    @Test
    fun `창 경계 - 시작 시각은 포함, 기상 시각은 제외`() {
        assertFalse(decide(end - 30 * minute - 1))
        assertTrue(decide(end - 30 * minute))
        assertTrue(decide(end - 1))
        assertFalse(decide(end))
    }

    @Test
    fun `범위마다 창 크기가 달라진다`() {
        assertFalse(decide(end - 20 * minute, range = 15))
        assertTrue(decide(end - 20 * minute, range = 30))
        assertTrue(decide(end - 50 * minute, range = 60))
    }

    @Test
    fun `꺼져 있거나 범위가 0이면 깨우지 않는다`() {
        assertFalse(decide(end - 10 * minute, enabled = false))
        assertFalse(decide(end - 10 * minute, range = 0))
    }

    @Test
    fun `mock 모드에서는 깨우지 않는다`() {
        assertFalse(decide(end - 10 * minute, isMock = true))
    }

    @Test
    fun `창이 열린 뒤에 측정을 시작했으면 정시 알람만 울린다`() {
        assertFalse(decide(end - 5 * minute, startAt = end - 20 * minute))
        assertTrue(decide(end - 5 * minute, startAt = end - 30 * minute))
    }
}
