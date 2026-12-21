package com.somniwave.app.domain.resettle

import com.somniwave.app.enum_.SleepStageType
import com.somniwave.app.testing.TestModels
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ResettleTest {
    private fun eligible(elapsedMin: Long = 120, alarmOn: Boolean = true, untilAlarmMin: Long = 180, standby: Boolean = false) =
        Resettle.isEligible(
            isTracking = true, isAlarmStandby = standby, isLowBatteryMode = false,
            elapsedMillis = elapsedMin * 60_000, isWakeAlarmEnabled = alarmOn, millisUntilAlarm = untilAlarmMin * 60_000,
        )

    @Test
    fun `밤중에만 열린다`() {
        assertTrue(eligible())
        assertFalse(eligible(elapsedMin = 10))
        assertFalse(eligible(untilAlarmMin = 30))
        assertTrue(eligible(alarmOn = false, untilAlarmMin = 30))
        assertFalse(eligible(standby = true))
    }

    @Test
    fun `날숨에서만 음량이 살짝 내려간다`() {
        assertEquals(1f, Resettle.breathVolumeFactor(1_000))
        assertEquals(1f - Resettle.EXHALE_DIP, Resettle.breathVolumeFactor(Resettle.INHALE_MILLIS + Resettle.EXHALE_MILLIS / 2), 1e-4f)
        assertEquals(0.5f, Resettle.fadeInFactor(Resettle.FADE_IN_MILLIS / 2))
        assertEquals(1f, Resettle.fadeInFactor(Resettle.FADE_IN_MILLIS * 2))
    }

    @Test
    fun `깬 구간에서 연 뒤 다시 잠들기까지 분`() {
        val t0 = LocalDateTime(2026, 12, 11, 2, 0)
        val stages = listOf(
            TestModels.stage(SleepStageType.LIGHT, LocalDateTime(2026, 12, 11, 1, 0), 60),
            TestModels.stage(SleepStageType.AWAKE, t0, 20),
            TestModels.stage(SleepStageType.LIGHT, LocalDateTime(2026, 12, 11, 2, 20), 60),
        )
        assertEquals(15, Resettle.minutesToFallAsleep(LocalDateTime(2026, 12, 11, 2, 5), stages))
        // 자는 구간 중에 연 경우는 판단하지 않는다.
        assertNull(Resettle.minutesToFallAsleep(LocalDateTime(2026, 12, 11, 1, 30), stages))
    }
}
