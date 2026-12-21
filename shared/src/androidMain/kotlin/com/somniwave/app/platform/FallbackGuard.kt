package com.somniwave.app.platform

import android.content.Context
import com.somniwave.app.util.PreferencesKeys

/**
 * 기상 알람의 정상 경로(서비스 생존)와 백업 경로(콜드스타트)가 서로 밟지 않게 막는
 * 가드. [WakeAlarmFallbackReceiver]는 아직 Koin이 올라오기 전(Application.onCreate는
 * 이미 끝났지만 AndroidTrackingManager 싱글턴은 아직 없을 수 있는 시점)에 이 값을
 * 읽고 써야 하므로, 일부러 Koin/ObservableSettings를 거치지 않고 원시 SharedPreferences를
 * 직접 연다 — [BootCompletedReceiver]가 이미 쓰는 것과 같은 파일("sleepytime_prefs")이다.
 *
 * [markPrimaryAlarmFired]/[markFallbackHandling]은 동기 commit()을 쓴다 — apply()의
 * 비동기 디스크 쓰기를 기다리다 레이스가 벌어지는 걸 피하기 위해서다(적은 빈도로만
 * 호출되므로 커밋 지연이 문제되지 않는다).
 */
object FallbackGuard {
    private const val PREFS_NAME = "sleepytime_prefs"

    /** 앱 설정과 같은 SharedPreferences 파일. */
    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 정상 경로(triggerWakeAlarm)가 알람음을 울리기 직전에 호출한다. */
    fun markPrimaryAlarmFired(context: Context) {
        prefs(context).edit().putBoolean(PreferencesKeys.WakeAlarm.PRIMARY_FIRED, true).commit()
    }

    /** 다음 측정 시작 시 이전 밤의 플래그가 남아 있지 않도록 초기화한다. */
    fun resetPrimaryAlarmFired(context: Context) {
        prefs(context).edit().putBoolean(PreferencesKeys.WakeAlarm.PRIMARY_FIRED, false).commit()
    }

    /** 이번 밤 정상 경로가 이미 알람을 울렸는지(그렇다면 백업 알람은 무시한다). */
    fun wasPrimaryAlarmFired(context: Context): Boolean =
        prefs(context).getBoolean(PreferencesKeys.WakeAlarm.PRIMARY_FIRED, false)

    /** 백업 알람 리시버가 콜드스타트 복구를 시작하기 직전, 가장 먼저 호출해야 한다. */
    fun markFallbackHandling(context: Context, sessionId: String) {
        prefs(context).edit()
            .putString(PreferencesKeys.WakeAlarm.FALLBACK_HANDLING_SESSION_ID, sessionId)
            .commit()
    }

    /** [sessionId] 세션을 백업 알람이 지금 복구하는 중인지. */
    fun isFallbackHandling(context: Context, sessionId: String): Boolean =
        prefs(context).getString(PreferencesKeys.WakeAlarm.FALLBACK_HANDLING_SESSION_ID, null) == sessionId

    /** 백업 알람이 지킬 기상 시각과 세션을 기록한다(체크포인트 리시버가 다시 걸 때 읽는다). */
    fun setBackupTarget(context: Context, sessionId: String, wakeAtMillis: Long) {
        prefs(context).edit()
            .putLong(PreferencesKeys.WakeAlarm.BACKUP_WAKE_AT, wakeAtMillis)
            .putString(PreferencesKeys.WakeAlarm.BACKUP_SESSION_ID, sessionId)
            .putBoolean(PreferencesKeys.WakeAlarm.INTERRUPTED_NOTICE_SHOWN, false)
            .commit()
    }

    /** 백업 알람이 지키는 기상 시각. 예약이 없으면 null. */
    fun backupWakeAt(context: Context): Long? =
        prefs(context).takeIf { it.contains(PreferencesKeys.WakeAlarm.BACKUP_WAKE_AT) }
            ?.getLong(PreferencesKeys.WakeAlarm.BACKUP_WAKE_AT, 0L)

    fun backupSessionId(context: Context): String? =
        prefs(context).getString(PreferencesKeys.WakeAlarm.BACKUP_SESSION_ID, null)

    fun clearBackupTarget(context: Context) {
        prefs(context).edit()
            .remove(PreferencesKeys.WakeAlarm.BACKUP_WAKE_AT)
            .remove(PreferencesKeys.WakeAlarm.BACKUP_SESSION_ID)
            .commit()
    }

    /** 알람 대기 모드로 들어간다 — 측정은 끝났고 [wakeAtMillis]의 알람만 남았다. */
    fun enterStandby(context: Context, wakeAtMillis: Long) {
        prefs(context).edit().putLong(PreferencesKeys.WakeAlarm.STANDBY_WAKE_AT, wakeAtMillis).commit()
    }

    /** 알람 대기 중이면 그 기상 시각, 아니면 null. */
    fun standbyWakeAt(context: Context): Long? =
        prefs(context).takeIf { it.contains(PreferencesKeys.WakeAlarm.STANDBY_WAKE_AT) }
            ?.getLong(PreferencesKeys.WakeAlarm.STANDBY_WAKE_AT, 0L)

    fun clearStandby(context: Context) {
        prefs(context).edit().remove(PreferencesKeys.WakeAlarm.STANDBY_WAKE_AT).commit()
    }

    /** 측정·대기 루프의 생존 신호. 분마다 한 번이라 apply()로 충분하다. */
    fun recordHeartbeat(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(PreferencesKeys.WakeAlarm.HEARTBEAT_AT, nowMillis).apply()
    }

    fun lastHeartbeat(context: Context): Long =
        prefs(context).getLong(PreferencesKeys.WakeAlarm.HEARTBEAT_AT, 0L)

    /** 백업 경로(알림 채널 사운드)가 울리기 시작했다. 정상 경로는 이 값을 보고 같이 울리지 않는다. */
    fun markFallbackRinging(context: Context) {
        prefs(context).edit().putBoolean(PreferencesKeys.WakeAlarm.FALLBACK_RINGING, true).commit()
    }

    fun isFallbackRinging(context: Context): Boolean =
        prefs(context).getBoolean(PreferencesKeys.WakeAlarm.FALLBACK_RINGING, false)

    fun clearFallbackRinging(context: Context) {
        prefs(context).edit().putBoolean(PreferencesKeys.WakeAlarm.FALLBACK_RINGING, false).commit()
    }

    /** "측정이 중단됐어요" 안내를 이번 밤 한 번만 띄우기 위한 플래그. 처음 세웠으면 true. */
    fun markInterruptedNoticeShown(context: Context): Boolean {
        val p = prefs(context)
        if (p.getBoolean(PreferencesKeys.WakeAlarm.INTERRUPTED_NOTICE_SHOWN, false)) return false
        p.edit().putBoolean(PreferencesKeys.WakeAlarm.INTERRUPTED_NOTICE_SHOWN, true).commit()
        return true
    }

    /** 백업 경로가 쓸 알람음. 정상 경로가 설정을 읽을 때마다 갱신해 둔다. */
    fun saveAlarmSound(context: Context, soundId: String, vibrate: Boolean) {
        prefs(context).edit()
            .putString(PreferencesKeys.WakeAlarm.SOUND_ID, soundId)
            .putBoolean(PreferencesKeys.WakeAlarm.SOUND_VIBRATE, vibrate)
            .apply()
    }

    fun alarmSoundId(context: Context): String? =
        prefs(context).getString(PreferencesKeys.WakeAlarm.SOUND_ID, null)

    fun alarmSoundVibrate(context: Context): Boolean =
        prefs(context).getBoolean(PreferencesKeys.WakeAlarm.SOUND_VIBRATE, false)

    /**
     * 프로세스가 죽은 채로 알림에서 알람을 끈 경우, 남아 있는 측정 세션 정보를 지운다. 안 지우면 다음
     * 실행 때 AndroidTrackingManager 가 "기상 시각이 지난 중단 세션"으로 보고 알람을 다시 울린다.
     * [ActiveSessionStore]와 같은 파일·키다(그쪽은 Koin 이 있어야 쓸 수 있어 여기서 직접 지운다).
     */
    fun clearActiveSession(context: Context) {
        prefs(context).edit()
            .remove(PreferencesKeys.Session.KEY_SESSION_ID)
            .remove(PreferencesKeys.Session.KEY_START_TIME)
            .remove(PreferencesKeys.Session.KEY_DURATION)
            .remove(PreferencesKeys.Session.KEY_MUSIC_NAME)
            .remove(PreferencesKeys.Session.KEY_ALARM_ENABLED)
            .commit()
    }

    /** 콜드스타트 복구(또는 정상 종료)가 끝나면 다음 세션을 위해 지운다. */
    fun clearFallbackHandling(context: Context) {
        prefs(context).edit().remove(PreferencesKeys.WakeAlarm.FALLBACK_HANDLING_SESSION_ID).commit()
    }

    /**
     * [ActiveSessionStore]와 같은 키를 Koin 없이 직접 읽는다 — 리시버가 Koin을 거치면
     * AndroidTrackingManager 싱글턴이 그 자리에서 만들어지고, 그 init이 바로 이 값을
     * "중단된 세션"으로 치고 지워버린다. 복구가 그 값을 다 읽기 전에 사라지는 셈이라
     * 반드시 원시 접근으로 먼저 스냅샷을 떠야 한다.
     */
    /** 진행 중 세션의 기상 알람이 꺼져 있으면 false(값이 없던 예전 세션은 켜진 것으로 본다). */
    fun isActiveSessionAlarmEnabled(context: Context): Boolean =
        prefs(context).getBoolean(PreferencesKeys.Session.KEY_ALARM_ENABLED, true)

    fun peekActiveSession(context: Context): ActiveSessionSnapshot? {
        val p = prefs(context)
        val sessionId = p.getString(PreferencesKeys.Session.KEY_SESSION_ID, null) ?: return null
        if (!p.contains(PreferencesKeys.Session.KEY_START_TIME)) return null
        val startTimeMillis = p.getLong(PreferencesKeys.Session.KEY_START_TIME, 0L)
        if (!p.contains(PreferencesKeys.Session.KEY_DURATION)) return null
        val duration = p.getInt(PreferencesKeys.Session.KEY_DURATION, 0)
        return ActiveSessionSnapshot(
            sessionId = sessionId,
            startTimeMillis = startTimeMillis,
            duration = duration,
            musicName = p.getString(PreferencesKeys.Session.KEY_MUSIC_NAME, null)
        )
    }
}
