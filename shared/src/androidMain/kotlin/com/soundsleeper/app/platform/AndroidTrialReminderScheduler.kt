package com.soundsleeper.app.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

/**
 * AlarmManager로 체험 종료 안내([TrialReminderReceiver])를 한 번 예약한다.
 * 정각일 필요가 없어 exact 권한 없이 `setAndAllowWhileIdle`을 쓴다(도즈 중에도 대략 그 시각에 울린다).
 * 예약 시각은 [PREFS]에 남겨 재부팅 때 [BootCompletedReceiver]가 다시 건다.
 */
class AndroidTrialReminderScheduler(private val context: Context) : TrialReminderScheduler {

    private val alarmManager by lazy { context.getSystemService(AlarmManager::class.java) }

    override fun schedule(triggerAtMillis: Long) {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent())
        prefs().edit().putLong(KEY_TRIGGER_AT, triggerAtMillis).apply()
        QaLog.log(QaEvent.NOTI_SCHEDULE, "kind" to "trial_end", "action" to "schedule", "nextAt" to triggerAtMillis)
    }

    override fun cancel() {
        alarmManager.cancel(pendingIntent())
        prefs().edit().remove(KEY_TRIGGER_AT).apply()
        QaLog.log(QaEvent.NOTI_SCHEDULE, "kind" to "trial_end", "action" to "cancel")
    }

    /** 재부팅 뒤 다시 걸기. 알릴 시각이 이미 지났으면 지운다. */
    fun rearmAfterBoot(): Boolean {
        val at = prefs().getLong(KEY_TRIGGER_AT, -1L)
        if (at <= System.currentTimeMillis()) {
            prefs().edit().remove(KEY_TRIGGER_AT).apply()
            return false
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent())
        return true
    }

    private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 예약·취소에 같은 PendingIntent를 써야 취소된다. */
    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, TrialReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val REQUEST_CODE = 3002
        private const val PREFS = "sleepytime_prefs"
        private const val KEY_TRIGGER_AT = "trial_reminder_trigger_at"
    }
}
