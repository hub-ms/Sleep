package com.soundsleeper.app.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.soundsleeper.app.MainActivity
import com.soundsleeper.app.R
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.trial_reminder_channel_name
import com.soundsleeper.app.resources.trial_reminder_text
import com.soundsleeper.app.resources.trial_reminder_title
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import kotlin.time.ExperimentalTime

/** 무료 체험 종료 2일 전 "곧 결제돼요" 안내 알림. 알림 권한이 꺼져 있으면 아무것도 하지 않는다. */
@UnstableApi
@OptIn(
    ExperimentalTime::class,
    ExperimentalMaterial3Api::class,
    InternalVoyagerApi::class,
    ExperimentalCoroutinesApi::class,
    ExperimentalSettingsApi::class
)
class TrialReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        context.getSharedPreferences("sleepytime_prefs", Context.MODE_PRIVATE)
            .edit().remove("trial_reminder_trigger_at").apply()
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            QaLog.log(QaEvent.NOTI_SUPPRESSED, "kind" to "trial_end", "reason" to "notifications_disabled")
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val title = getString(Res.string.trial_reminder_title)
                val text = getString(Res.string.trial_reminder_text)
                createNotificationChannel(context, getString(Res.string.trial_reminder_channel_name))

                val openPending = PendingIntent.getActivity(
                    context,
                    OPEN_REQUEST_CODE,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    },
                    PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_sleep)
                    .setAutoCancel(true)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(openPending)
                    .build()
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
                QaLog.log(QaEvent.NOTI_POST, "kind" to "trial_end", "notificationId" to NOTIFICATION_ID, "at" to System.currentTimeMillis())
            } finally {
                pending.finish()
            }
        }
    }

    private fun createNotificationChannel(context: Context, name: String) {
        val channel = NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_DEFAULT)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val NOTIFICATION_ID = 2003
        private const val OPEN_REQUEST_CODE = 2004
        private const val CHANNEL_ID = "trial_reminder_channel"
    }
}
