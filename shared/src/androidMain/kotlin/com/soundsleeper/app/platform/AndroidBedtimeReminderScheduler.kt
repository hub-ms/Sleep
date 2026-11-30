package com.soundsleeper.app.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.util.UnstableApi
import java.util.Calendar
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

/** AlarmManager로 매일 취침 알림([BedtimeReminderReceiver])을 예약한다. */
@UnstableApi
class AndroidBedtimeReminderScheduler(private val context: Context) : BedtimeReminderScheduler {

    private val alarmManager by lazy { context.getSystemService(AlarmManager::class.java) }

    override fun schedule(hour: Int, minute: Int) {
        val triggerAtMillis = nextTriggerMillis(hour, minute)
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            AlarmManager.INTERVAL_DAY,
            pendingIntent()
        )
        QaLog.log(
            QaEvent.NOTI_SCHEDULE, "kind" to "bedtime", "action" to "schedule", "hour" to hour, "minute" to minute,
            "nextAt" to triggerAtMillis, "repeat" to "daily_inexact",
        )
    }

    override fun cancel() {
        alarmManager.cancel(pendingIntent())
        QaLog.log(QaEvent.NOTI_SCHEDULE, "kind" to "bedtime", "action" to "cancel")
    }


    /** 취침 알림 리시버를 깨우는 PendingIntent(예약·취소에 같은 것을 써야 취소된다). */
    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, BedtimeReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** 다음 [hour]:[minute] 시각(이미 지났으면 내일)의 epoch ms. */
    private fun nextTriggerMillis(hour: Int, minute: Int): Long {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        return calendar.timeInMillis
    }

    companion object {
        private const val REQUEST_CODE = 3001
    }
}