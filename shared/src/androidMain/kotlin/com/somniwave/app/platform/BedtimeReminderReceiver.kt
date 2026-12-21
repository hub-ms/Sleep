package com.somniwave.app.platform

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
import com.somniwave.app.MainActivity
import com.somniwave.app.R
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlin.time.ExperimentalTime
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

@UnstableApi
@OptIn(
    ExperimentalTime::class,
    ExperimentalMaterial3Api::class,
    InternalVoyagerApi::class,
    ExperimentalCoroutinesApi::class,
    ExperimentalSettingsApi::class
)
/** 취침 알림 시각에 "취침 시각이에요" 알림을 띄우는 리시버. 알림 권한이 꺼져 있으면 아무것도 하지 않는다. */
class BedtimeReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            QaLog.log(QaEvent.NOTI_SUPPRESSED, "kind" to "bedtime", "reason" to "notifications_disabled")
            return
        }

        createNotificationChannel(context)

        val openPending = PendingIntent.getActivity(
            context,
            // 측정 서비스 알림과 requestCode(0)를 공유하면 extra 가 섞이므로 따로 쓴다.
            OPEN_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                putExtra(QaIntentSource.EXTRA, QaIntentSource.BEDTIME_NOTIFICATION)
            },
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            // setSmallIcon이 없으면 notify()가 IllegalArgumentException을 던진다.
            .setSmallIcon(R.drawable.ic_notification_monochrome)
            .setAutoCancel(true)
            .setContentTitle("취침 시각이에요")
            .setContentText("수면 준비를 시작해보세요")
            .setContentIntent(openPending)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        QaLog.log(QaEvent.NOTI_POST, "kind" to "bedtime", "notificationId" to NOTIFICATION_ID, "at" to System.currentTimeMillis())
    }

    /** 취침 알림 채널을 만든다(이미 있으면 그대로). */
    private fun createNotificationChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "취침 시각 알림",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "설정한 취침 시각에 맞춰 알림을 보내드립니다"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val NOTIFICATION_ID = 2001
        private const val OPEN_REQUEST_CODE = 2002
        private const val CHANNEL_ID = "bedtime_reminder_channel"
    }
}