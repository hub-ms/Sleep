package com.somniwave.app.platform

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
    standbyActive: Boolean = false,
): FallbackWakeDecision {
    // 알람 대기 모드: 측정 세션은 이미 끝났고(리포트 저장 완료) 알람만 남아 있다.
    // 세션 일치 검사를 할 대상이 없으므로 정상 경로가 울렸는지만 본다.
    if (standbyActive) {
        return if (primaryAlarmFired) FallbackWakeDecision.PRIMARY_ALREADY_FIRED else FallbackWakeDecision.HANDLE
    }
    if (!hasActiveSession || (expectedSessionId != null && actualSessionId != expectedSessionId)) {
        return FallbackWakeDecision.SESSION_MISMATCH
    }
    if (primaryAlarmFired) return FallbackWakeDecision.PRIMARY_ALREADY_FIRED
    return FallbackWakeDecision.HANDLE
}

/** 백업 알람에 붙이는 여유. 정상 경로(1초 폴링)가 항상 먼저 울리고 백업을 취소하게 한다. */
const val BACKUP_GRACE_MILLIS = 5_000L

/** 남은 시간이 이보다 짧으면 중간 체크포인트 없이 기상 시각에 바로 건다. */
const val BACKUP_FINAL_LEG_MILLIS = 3 * 60_000L

/**
 * 다음 백업 알람(부정확, setAndAllowWhileIdle)을 언제 걸지 정한다.
 *
 * 부정확 알람은 예정보다 **일찍** 울리지는 않지만, 남은 시간에 비례해(최대 약 75%) **늦게**
 * 울릴 수 있다. 8시간 뒤에 한 번만 걸면 이론상 몇 시간이 밀린다. 그래서 남은 시간의 절반
 * 지점에 체크포인트를 걸고, 깨어날 때마다 다시 거는 식으로 기상 시각에 가까워질수록 지연
 * 폭을 줄인다. 체크포인트가 최대한 늦게 울려도(절반 + 그 75%) 기상 시각보다는 앞선다.
 */
fun nextBackupTrigger(nowMillis: Long, wakeAtMillis: Long): Long {
    val remaining = wakeAtMillis - nowMillis
    if (remaining <= BACKUP_FINAL_LEG_MILLIS) return wakeAtMillis + BACKUP_GRACE_MILLIS
    return nowMillis + remaining / 2
}

/** 백업 알람이 깨어났을 때: 아직 기상 전이면 다음 체크포인트만 다시 걸고, 지났으면 울린다. */
fun isBackupWakeDue(nowMillis: Long, wakeAtMillis: Long): Boolean = nowMillis >= wakeAtMillis

/** 측정·대기 루프가 남기는 heartbeat 가 이보다 오래됐으면 서비스 프로세스가 죽은 것으로 본다. */
const val HEARTBEAT_STALE_MILLIS = 2 * 60_000L

/** 마지막 heartbeat([lastHeartbeatMillis], 없으면 0)가 아직 살아 있다고 볼 만큼 최신인지. */
fun isHeartbeatFresh(nowMillis: Long, lastHeartbeatMillis: Long): Boolean =
    lastHeartbeatMillis > 0 && nowMillis - lastHeartbeatMillis in 0..HEARTBEAT_STALE_MILLIS

/** 이 잔량(%) 이하에서 충전 중이 아니면 수면 분석을 멈추고 알람만 지킨다. */
const val LOW_BATTERY_THRESHOLD_PERCENT = 15

/** 저배터리 모드로 들어가야 하는지. 잔량을 모르면(null) 들어가지 않는다. */
fun shouldEnterLowBattery(levelPercent: Int?, isCharging: Boolean): Boolean =
    !isCharging && levelPercent != null && levelPercent <= LOW_BATTERY_THRESHOLD_PERCENT
