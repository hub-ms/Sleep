package com.soundsleeper.app.platform

import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.util.PreferencesKeys.Session.KEY_ALARM_ENABLED
import com.soundsleeper.app.util.PreferencesKeys.Session.KEY_DURATION
import com.soundsleeper.app.util.PreferencesKeys.Session.KEY_MUSIC_NAME
import com.soundsleeper.app.util.PreferencesKeys.Session.KEY_SESSION_ID
import com.soundsleeper.app.util.PreferencesKeys.Session.KEY_START_TIME

/** [ActiveSessionStore.getActiveSession]이 복원해 돌려주는, 중단된 측정 세션의 식별 정보. */
data class ActiveSessionSnapshot(
    val sessionId: String,
    val startTimeMillis: Long,
    val duration: Int,
    val musicName: String?
)

/**
 * 지금 진행 중인 측정 세션의 식별 정보를 설정(ObservableSettings)에 평범한 값으로 저장해 두는 저장소.
 * 앱이 재시작되거나 프로세스가 죽었다가 돌아왔을 때도 "측정 중인 세션이 있었는지"를
 * 알 수 있게 하기 위한 것으로, [AndroidTrackingManager]가 측정 시작/종료 시점에 쓰고 지운다.
 */
class ActiveSessionStore(
    private val settings: ObservableSettings
) {
    /** 측정 시작 시 세션 ID·시작 시각·목표 시간·재생 곡을 저장한다. */
    fun save(
        sessionId: String,
        startTimeMillis: Long,
        duration: Int,
        musicName: String?
    ) {
        settings.putString(KEY_SESSION_ID, sessionId)
        settings.putLong(KEY_START_TIME, startTimeMillis)
        settings.putInt(KEY_DURATION, duration)
        musicName?.let { settings.putString(KEY_MUSIC_NAME, it) }
            ?: settings.remove(KEY_MUSIC_NAME)
    }

    /**
     * 정상 종료(finish/clear) 없이 프로세스가 죽었다가 다시 떠서 이 값이 아직 남아 있다면,
     * 지난 측정이 중간에 끊긴 것이다. [AndroidTrackingManager]가 시작 시점에 이 값을 읽어
     * 사용자에게 알리고 [clear]로 정리한다 — 센서/예측 히스토리는 프로세스와 함께 이미
     * 사라졌으므로 측정을 이어서 재개하는 것은 불가능하고, 여기서 할 수 있는 건 무손실 인지뿐이다.
     */
    fun getActiveSession(): ActiveSessionSnapshot? {
        val sessionId = settings.getStringOrNull(KEY_SESSION_ID) ?: return null
        val startTimeMillis = settings.getLongOrNull(KEY_START_TIME) ?: return null
        val duration = settings.getIntOrNull(KEY_DURATION) ?: return null
        return ActiveSessionSnapshot(
            sessionId = sessionId,
            startTimeMillis = startTimeMillis,
            duration = duration,
            musicName = settings.getStringOrNull(KEY_MUSIC_NAME)
        )
    }

    /** 측정 중 기상 알람을 켜고 끈 상태를 남긴다(재부팅 복구가 꺼진 알람을 되살리지 않도록). */
    fun setAlarmEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_ALARM_ENABLED, enabled)
    }

    /** 측정 중 기상 시각을 바꾸면 재부팅 복구가 새 시각으로 알람을 걸도록 목표 시간(분)도 갱신한다. */
    fun updateDuration(durationMinutes: Int) {
        if (settings.getStringOrNull(KEY_SESSION_ID) != null) settings.putInt(KEY_DURATION, durationMinutes)
    }

    /** 정상 종료·취소 시 저장된 진행 중 세션 정보를 지운다. */
    fun clear() {
        settings.remove(KEY_ALARM_ENABLED)
        settings.remove(KEY_SESSION_ID)
        settings.remove(KEY_START_TIME)
        settings.remove(KEY_DURATION)
        settings.remove(KEY_MUSIC_NAME)
    }
}