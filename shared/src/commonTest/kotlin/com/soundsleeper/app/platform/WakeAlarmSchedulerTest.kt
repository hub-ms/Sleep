package com.soundsleeper.app.platform

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 백업 알람(WakeAlarmFallbackReceiver)이 fire됐을 때 복구를 시작해야 하는지 판정하는
 * [decideFallbackWake]의 회귀 테스트. 알람을 놓치면(복구를 안 하거나, 반대로 이미 끝난
 * 세션을 다시 깨우면) 사용자가 바로 체감하는 safety-critical 경로다.
 */
class WakeAlarmSchedulerTest {

    @Test
    fun `활성 세션이 없으면 묵은 알람으로 보고 무시한다`() {
        val decision = decideFallbackWake(
            hasActiveSession = false,
            actualSessionId = null,
            expectedSessionId = "session-1",
            primaryAlarmFired = false,
        )
        assertEquals(FallbackWakeDecision.SESSION_MISMATCH, decision)
    }

    @Test
    fun `알람이 가리키는 세션과 지금 세션이 다르면 무시한다`() {
        val decision = decideFallbackWake(
            hasActiveSession = true,
            actualSessionId = "session-2",
            expectedSessionId = "session-1",
            primaryAlarmFired = false,
        )
        assertEquals(FallbackWakeDecision.SESSION_MISMATCH, decision)
    }

    @Test
    fun `정상 경로가 이미 울렸으면 백업은 무시한다`() {
        val decision = decideFallbackWake(
            hasActiveSession = true,
            actualSessionId = "session-1",
            expectedSessionId = "session-1",
            primaryAlarmFired = true,
        )
        assertEquals(FallbackWakeDecision.PRIMARY_ALREADY_FIRED, decision)
    }

    @Test
    fun `세션이 일치하고 정상 경로가 안 울렸으면 복구를 시작한다`() {
        val decision = decideFallbackWake(
            hasActiveSession = true,
            actualSessionId = "session-1",
            expectedSessionId = "session-1",
            primaryAlarmFired = false,
        )
        assertEquals(FallbackWakeDecision.HANDLE, decision)
    }

    @Test
    fun `알람 Intent에 세션 ID가 없으면 세션 일치 검사를 건너뛰고 복구한다`() {
        // 구버전 알람(세션 ID 없이 예약됐던)이 fire되는 경우를 대비한 하위호환 경로.
        val decision = decideFallbackWake(
            hasActiveSession = true,
            actualSessionId = "session-1",
            expectedSessionId = null,
            primaryAlarmFired = false,
        )
        assertEquals(FallbackWakeDecision.HANDLE, decision)
    }
}
