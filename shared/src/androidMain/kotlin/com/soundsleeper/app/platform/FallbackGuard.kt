package com.soundsleeper.app.platform

import android.content.Context
import com.soundsleeper.app.util.PreferencesKeys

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
