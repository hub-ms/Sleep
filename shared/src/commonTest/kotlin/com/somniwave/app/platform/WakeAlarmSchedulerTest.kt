package com.somniwave.app.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
    fun `알람 대기 모드면 활성 세션이 없어도 울린다`() {
        val decision = decideFallbackWake(
            hasActiveSession = false,
            actualSessionId = null,
            expectedSessionId = "session-1",
            primaryAlarmFired = false,
            standbyActive = true,
        )
        assertEquals(FallbackWakeDecision.HANDLE, decision)
    }

    @Test
    fun `알람 대기 모드라도 정상 경로가 이미 울렸으면 무시한다`() {
        val decision = decideFallbackWake(
            hasActiveSession = false,
            actualSessionId = null,
            expectedSessionId = null,
            primaryAlarmFired = true,
            standbyActive = true,
        )
        assertEquals(FallbackWakeDecision.PRIMARY_ALREADY_FIRED, decision)
    }

    @Test
    fun `체크포인트는 남은 시간의 절반 지점이고 최대로 밀려도 기상 시각 전이다`() {
        val now = 0L
        val wakeAt = 8 * 60 * 60_000L
        val next = nextBackupTrigger(now, wakeAt)
        assertEquals(wakeAt / 2, next)
        // 부정확 알람의 최대 지연(남은 시간의 75%)을 더해도 기상 시각보다 앞선다.
        assertTrue(next + (next - now) * 3 / 4 < wakeAt)
    }

    @Test
    fun `기상 3분 전부터는 기상 시각에 여유를 더해 바로 건다`() {
        val wakeAt = 10 * 60_000L
        assertEquals(wakeAt + BACKUP_GRACE_MILLIS, nextBackupTrigger(wakeAt - BACKUP_FINAL_LEG_MILLIS, wakeAt))
        assertEquals(wakeAt + BACKUP_GRACE_MILLIS, nextBackupTrigger(wakeAt + 1_000L, wakeAt))
    }

    @Test
    fun `체크포인트를 반복하면 유한한 횟수 안에 마지막 구간에 도달한다`() {
        var now = 0L
        val wakeAt = 10 * 60 * 60_000L
        var steps = 0
        while (nextBackupTrigger(now, wakeAt) < wakeAt) {
            now = nextBackupTrigger(now, wakeAt)
            steps++
        }
        assertTrue(steps in 1..15, "steps=$steps")
    }

    @Test
    fun `기상 시각이 지나야 울린다`() {
        assertFalse(isBackupWakeDue(nowMillis = 999L, wakeAtMillis = 1_000L))
        assertTrue(isBackupWakeDue(nowMillis = 1_000L, wakeAtMillis = 1_000L))
    }

    @Test
    fun `heartbeat 가 2분 넘게 끊기면 죽은 것으로 본다`() {
        val now = 10 * 60_000L
        assertTrue(isHeartbeatFresh(now, now - 60_000L))
        assertFalse(isHeartbeatFresh(now, now - HEARTBEAT_STALE_MILLIS - 1))
        assertFalse(isHeartbeatFresh(now, 0L))
    }

    @Test
    fun `충전 중이 아니고 15퍼센트 이하일 때만 저배터리 모드`() {
        assertTrue(shouldEnterLowBattery(15, isCharging = false))
        assertFalse(shouldEnterLowBattery(16, isCharging = false))
        assertFalse(shouldEnterLowBattery(5, isCharging = true))
        assertFalse(shouldEnterLowBattery(null, isCharging = false))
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
