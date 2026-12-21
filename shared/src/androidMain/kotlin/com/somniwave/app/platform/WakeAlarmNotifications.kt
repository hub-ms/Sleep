package com.somniwave.app.platform

import android.app.Notification
import com.somniwave.app.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.somniwave.app.MainActivity
import com.somniwave.app.resources.Res
import io.ktor.network.selector.SelectInterest.Companion.flags
import kotlinx.coroutines.ExperimentalCoroutinesApi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.ExperimentalTime

/**
 * 기상 알람 관련 알림을 한곳에서 만든다. 서비스(정상 경로)와 리시버(백업 경로)가 같이 쓴다.
 *
 * - **백업 울림**([postBackupRing]): 서비스 프로세스가 죽은 뒤 부정확 알람으로 깨어난 경우. 정확 알람이
 *   아니면 백그라운드에서 포그라운드 서비스를 띄울 수 없어, 사용자가 고른 알람음을 **채널 사운드**로
 *   걸고 `FLAG_INSISTENT`로 끌 때까지 반복한다. 채널 사운드는 생성 후 바꿀 수 없어 음원마다 채널을 둔다.
 * - **정상 울림 헤드업**([postPrimaryHeadsUp]): 소리는 서비스의 ExoPlayer(USAGE_ALARM)가 내고, 이 알림은
 *   소리 없이 헤드업 배너만 띄운다. 측정 알림은 setOnlyAlertOnce 라 문구만 바뀌고 배너가 뜨지 않는다.
 * - **중단 안내**([postInterruptedNotice]): 측정이 끊겼지만 알람은 울린다는 안내.
 */
@UnstableApi
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalSettingsApi
@ExperimentalCoroutinesApi
@InternalVoyagerApi
object WakeAlarmNotifications {
    /** 이 extra 를 달고 MainActivity 가 열리면 기상(알람 끄기) 화면으로 간다. */
    const val EXTRA_OPEN_WAKE_ALARM = "extra_open_wake_alarm"

    const val RING_NOTIFICATION_ID = 1002
    private const val NOTICE_NOTIFICATION_ID = 1003

    /** 예전 기상 알람 채널. 사운드 설정이 없어 기본 알림음이 났다 — 지운다. */
    private const val LEGACY_CHANNEL_ID = "wake_alarm_channel"
    private const val VISUAL_CHANNEL_ID = "wake_alarm_visual_v2"
    private const val RING_CHANNEL_PREFIX = "wake_alarm_ring_ogg_v2_"
    private const val RING_VIBRATE_CHANNEL_ID = "wake_alarm_ring_vibrate"
    private const val NOTICE_CHANNEL_ID = "wake_alarm_notice"
    private const val DEFAULT_SOUND_ID = "alarm_bronze_tower"

    private val VIBRATION_PATTERN = longArrayOf(0, 800, 600, 800, 600, 800, 600)

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    /** 정상 경로 헤드업용(무음) 채널과 안내 채널을 만든다. 예전 채널은 지운다. 멱등. */
    fun ensureBaseChannels(context: Context) {
        val nm = manager(context)
        nm.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        // OGG 카탈로그 전환 이전 버전의 CC0 알람 채널은 새 음원으로 바꿀 수 없는 Android 정책상
        // 기존 ID를 재사용하지 않고 새 채널을 만들었다. 옛 채널은 설정 화면에서 혼동되지 않도록 제거한다.
        nm.notificationChannels
            .filter { it.id.startsWith("wake_alarm_ring_cc0_v1_") }
            .forEach { nm.deleteNotificationChannel(it.id) }
        nm.createNotificationChannel(
            NotificationChannel(VISUAL_CHANNEL_ID, "기상 알람", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "설정한 기상 시각에 표시되는 알람"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(NOTICE_CHANNEL_ID, "알람 안내", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "측정이 중단돼도 알람이 울린다는 안내"
                setShowBadge(false)
            }
        )
    }

    /** 알람음 id의 신규 OGG res/raw URI. 리소스가 없으면 기본 알람, 마지막으로 시스템 알람음을 사용한다. */
    private fun soundUri(context: Context, soundId: String): Uri {
        fun rawUri(id: String): Uri? {
            val resourceName = when (id) {
                "alarm_bronze_tower", "fire", "bird" -> "alarm_bronze_tower"
                "alarm_celesta_steps", "snow_steps", "cricket" -> "alarm_celesta_steps"
                "alarm_crystal_signal", "crickets", "piano" -> "alarm_crystal_signal"
                "alarm_harmonic_cascade", "takeoff", "wave" -> "alarm_harmonic_cascade"
                "alarm_rising_marimba", "lake", "upbeat" -> "alarm_rising_marimba"
                "alarm_soft_digital" -> "alarm_soft_digital"
                "alarm_warm_horn" -> "alarm_warm_horn"
                else -> return null
            }
            @Suppress("DiscouragedApi")
            val resId = context.resources.getIdentifier(resourceName, "raw", context.packageName)
            if (resId == 0) return null
            return Uri.Builder()
                .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
                .authority(context.packageName)
                .appendPath(resId.toString())
                .build()
        }
        return rawUri(soundId) ?: rawUri(DEFAULT_SOUND_ID)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
    }

    /** 백업 울림 채널. 진동 모드면 소리 없는 진동 채널, 아니면 알람음마다 하나. */
    private fun ensureRingChannel(context: Context, soundId: String, vibrateOnly: Boolean): String {
        val nm = manager(context)
        if (vibrateOnly) {
            nm.createNotificationChannel(
                NotificationChannel(RING_VIBRATE_CHANNEL_ID, "기상 알람(진동)", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                    enableVibration(true)
                    vibrationPattern = VIBRATION_PATTERN
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
            return RING_VIBRATE_CHANNEL_ID
        }
        val channelId = RING_CHANNEL_PREFIX + soundId
        if (nm.getNotificationChannel(channelId) == null) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "기상 알람 소리", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "앱이 종료된 뒤에도 고른 알람음으로 깨워요"
                    // USAGE_ALARM: 알람 볼륨으로 울리고, 방해금지에서도 알람 허용 설정을 따른다.
                    setSound(
                        soundUri(context, soundId),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    enableVibration(true)
                    vibrationPattern = VIBRATION_PATTERN
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }
        return channelId
    }

    private fun openWakePendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            RING_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_WAKE_ALARM, true)
                putExtra(QaIntentSource.EXTRA, QaIntentSource.SERVICE_NOTIFICATION)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun dismissPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            RING_NOTIFICATION_ID,
            Intent(context, WakeAlarmDismissReceiver::class.java).apply {
                action = WakeAlarmDismissReceiver.ACTION_DISMISS
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** 서비스 프로세스 없이 알림 채널 사운드로 울린다(끌 때까지 반복). */
    fun postBackupRing(context: Context) {
        ensureBaseChannels(context)
        val soundId = FallbackGuard.alarmSoundId(context) ?: DEFAULT_SOUND_ID
        val vibrateOnly = FallbackGuard.alarmSoundVibrate(context)
        val channelId = ensureRingChannel(context, soundId, vibrateOnly)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_monochrome)
            .setContentTitle("기상 시각이에요")
            .setContentText("눌러서 알람을 끄세요")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openWakePendingIntent(context))
            .addAction(0, "알람 끄기", dismissPendingIntent(context))
            .build()
            .apply { flags = flags or Notification.FLAG_INSISTENT }
        manager(context).notify(RING_NOTIFICATION_ID, notification)
    }

    /** 정상 경로가 울릴 때 띄우는 헤드업(소리는 서비스가 낸다). 탭하면 기상 화면. */
    fun postPrimaryHeadsUp(context: Context) {
        ensureBaseChannels(context)
        val notification = NotificationCompat.Builder(context, VISUAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_monochrome)
            .setContentTitle("기상 시각이에요")
            .setContentText("눌러서 알람을 끄세요")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(openWakePendingIntent(context))
            .build()
        manager(context).notify(RING_NOTIFICATION_ID, notification)
    }

    /** 측정이 끊겼지만 [wakeAtMillis]에 알람은 울린다는 안내. */
    fun postInterruptedNotice(context: Context, wakeAtMillis: Long) {
        ensureBaseChannels(context)
        val notification = NotificationCompat.Builder(context, NOTICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_monochrome)
            .setContentTitle("수면 측정이 중단됐어요")
            .setContentText("알람은 ${formatTime(wakeAtMillis)}에 정상적으로 울려요")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .addAction(0, "알람 끄기", dismissPendingIntent(context))
            .build()
        manager(context).notify(NOTICE_NOTIFICATION_ID, notification)
    }

    /** 울림·안내 알림을 모두 지운다. */
    fun cancelAll(context: Context) {
        val nm = manager(context)
        nm.cancel(RING_NOTIFICATION_ID)
        nm.cancel(NOTICE_NOTIFICATION_ID)
    }

    /** 알림 문구용 "오전 7:00" 형식. */
    fun formatTime(millis: Long): String =
        SimpleDateFormat("a h:mm", Locale.KOREA).format(Date(millis))
}
