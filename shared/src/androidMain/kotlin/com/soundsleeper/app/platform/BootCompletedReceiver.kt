package com.soundsleeper.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.soundsleeper.app.util.PreferencesKeys
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlin.time.ExperimentalTime
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

/** 재부팅하면 OS가 지운 취침 알림 예약을 저장된 설정대로 다시 건다. */
@UnstableApi
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalSettingsApi
@ExperimentalCoroutinesApi
@InternalVoyagerApi
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        QaLog.log(QaEvent.BOOT_REARM, "step" to "boot_completed")

        val prefs = context.getSharedPreferences("sleepytime_prefs", Context.MODE_PRIVATE)
        val isReminderEnabled = prefs.getBoolean(PreferencesKeys.Settings.KEY_REMINDER_ENABLED, true)
        if (isReminderEnabled) {
            val hour = prefs.getInt(PreferencesKeys.Settings.KEY_REMINDER_HOUR, 23)
            val minute = prefs.getInt(PreferencesKeys.Settings.KEY_REMINDER_MINUTE, 0)
            AndroidBedtimeReminderScheduler(context.applicationContext).schedule(hour, minute)
        }
        QaLog.log(QaEvent.BOOT_REARM, "target" to "bedtime_reminder", "rearmed" to isReminderEnabled)

        val trialRearmed = AndroidTrialReminderScheduler(context.applicationContext).rearmAfterBoot()
        QaLog.log(QaEvent.BOOT_REARM, "target" to "trial_reminder", "rearmed" to trialRearmed)

        // AlarmManager로 건 알람은 전부 재부팅으로 사라진다 — 측정이 끊긴 채로 재부팅됐다면
        // (ActiveSessionStore에 세션이 남아있다면) 기상 알람 백업도 다시 걸어야 한다.
        // 예정 시각이 이미 지났으면 AlarmManager가 즉시 울려 늦게라도 알람이 울리게 한다.
        FallbackGuard.peekActiveSession(context)?.let { session ->
            val triggerAtMillis = session.startTimeMillis + session.duration * 60_000L
            AndroidWakeAlarmScheduler(context.applicationContext)
                .schedule(session.sessionId, triggerAtMillis)
            QaLog.log(
                QaEvent.BOOT_REARM, "target" to "wake_alarm", "sessionId" to session.sessionId,
                "wakeAt" to triggerAtMillis, "alreadyDue" to (triggerAtMillis <= System.currentTimeMillis()),
            )
        } ?: QaLog.log(QaEvent.BOOT_REARM, "target" to "wake_alarm", "rearmed" to false, "reason" to "no_active_session")
    }
}