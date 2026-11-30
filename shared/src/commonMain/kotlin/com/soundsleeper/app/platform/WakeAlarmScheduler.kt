package com.soundsleeper.app.platform

/**
 * 측정 포그라운드 서비스의 1초 폴링 루프와 별개로, OS 레벨 알람을 기상 예정 시각에
 * 백업으로 예약해 두는 창구. 정상 경로([AndroidTrackingManager.triggerWakeAlarm])가
 * 먼저 울리면 반드시 [cancel]로 취소된다 — 여기까지 실제로 fire된다는 건 그 정상 경로를
 * 맡고 있던 프로세스가 죽었다는 뜻이다.
 */
interface WakeAlarmScheduler {
    /** [triggerAtMillis]에 울릴 백업 알람을 예약한다(기존 예약은 대체). */
    fun schedule(sessionId: String, triggerAtMillis: Long)
    /** 예약된 백업 알람을 취소한다. */
    fun cancel()
}

/** [decideFallbackWake]의 판정 결과. [WakeAlarmFallbackReceiver]가 로그/분기에 그대로 쓴다. */
enum class FallbackWakeDecision {
    /** 복구를 시작해야 한다. */
    HANDLE,
    /** 활성 세션이 없거나, 알람이 가리키는 세션이 지금 세션과 다르다 — 묵은 알람. */
    SESSION_MISMATCH,
    /** 정상 경로(측정 서비스의 1초 폴링 루프)가 이미 알람을 울렸다. */
    PRIMARY_ALREADY_FIRED,
}

/**
 * 백업 알람이 실제로 fire됐을 때 복구를 시작해야 하는지 판정하는 순수 로직.
 * [WakeAlarmFallbackReceiver]에서 Android Context/SharedPreferences([FallbackGuard]) 의존을
 * 떼어내 commonTest에서 바로 검증할 수 있게 분리했다.
 *
 * @param hasActiveSession 저장된 활성 세션(ActiveSessionStore)이 있는지.
 * @param actualSessionId 저장된 활성 세션의 ID. [hasActiveSession]이 false면 의미 없음.
 * @param expectedSessionId 알람 Intent에 담겨 온 세션 ID. 없으면(null) 세션 일치 검사를 건너뛴다.
 * @param primaryAlarmFired 정상 경로가 이미 알람을 울렸는지([FallbackGuard.wasPrimaryAlarmFired]).
 */
fun decideFallbackWake(
    hasActiveSession: Boolean,
    actualSessionId: String?,
    expectedSessionId: String?,
    primaryAlarmFired: Boolean,
): FallbackWakeDecision {
    if (!hasActiveSession || (expectedSessionId != null && actualSessionId != expectedSessionId)) {
        return FallbackWakeDecision.SESSION_MISMATCH
    }
    if (primaryAlarmFired) return FallbackWakeDecision.PRIMARY_ALREADY_FIRED
    return FallbackWakeDecision.HANDLE
}
