package com.somniwave.app.platform

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.somniwave.app.MainActivity
import com.somniwave.app.R
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.time.ExperimentalTime
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

/** 수면 측정을 이어 가는 마이크 타입 포그라운드 서비스. 알림을 띄우고 [AndroidTrackingManager]의 측정·알람 루프를 돌린다. */
@UnstableApi
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalSettingsApi
@ExperimentalCoroutinesApi
@InternalVoyagerApi
class SleepTrackingService : Service(), KoinComponent {
    private val trackingManager: AndroidTrackingManager by inject()
    private val notificationManager by lazy {
        getSystemService(NotificationManager::class.java)
    }

    private var wakeLock: PowerManager.WakeLock? = null

    companion object {
        const val ACTION_START = "ACTION_START"
        const val ACTION_FINISH = "ACTION_FINISH"
        const val EXTRA_SESSION_ID = "EXTRA_SESSION_ID"
        const val EXTRA_DURATION_MILLIS = "EXTRA_DURATION_MILLIS"
        const val EXTRA_MUSIC_NAME = "EXTRA_MUSIC_NAME"

        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "sleep_tracking_channel_v2"
        private const val DEFAULT_NOTIFICATION_TEXT = "수면을 측정하고 있어요"

        /**
         * 이 프로세스에서 서비스가 살아 있는지. 백업 알람 리시버가 매니저에 바로 울리라고 할지
         * (살아 있음), 알림 채널 사운드로 울릴지(죽었음)를 고른다. 프로세스가 죽으면 false 로 돌아간다.
         */
        @Volatile
        var isRunning: Boolean = false
            private set
    }

    /** 마지막으로 띄운 측정·대기 알림 문구와, 알람 대기 중이라 "알람 끄기" 버튼을 달지. */
    private var notificationText: String = DEFAULT_NOTIFICATION_TEXT
    private var notificationStandby: Boolean = false

    /** 서비스가 처음 생성될 때 알림 채널을 만들고, 트래킹 매니저에게 알림 갱신/종료 콜백을 등록한다. */
    override fun onCreate() {
        super.onCreate()
        QaLog.log(QaEvent.FGS, "step" to "create", "pid" to Process.myPid())
        isRunning = true
        createNotificationChannel()
        WakeAlarmNotifications.ensureBaseChannels(this)
        trackingManager.attachCallbacks(
            onNotificationUpdate = { text ->
                notificationText = text
                notificationStandby = trackingManager.trackingState.value.isAlarmStandby
                notificationManager.notify(NOTIFICATION_ID, createNotification())
            },
            onRequestStopForeground = {
                Log.d("SleepTrackingService", "onRequestStopForeground 콜백 호출됨")  // ⭐ 추가
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        )
        // 저배터리 모드: 분석을 멈추고 WakeLock 을 놓아 기상은 루프(깨어 있으면)와 백업 알람에 맡긴다.
        trackingManager.attachPowerCallbacks(onReleaseWakeLock = { releaseWakeLock() })
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        if (intent == null) {
            QaLog.log(
                QaEvent.FGS, "step" to "sticky_restart", "pid" to Process.myPid(),
                "isTracking" to trackingManager.trackingState.value.isTracking,
                "micGranted" to hasRecordAudioPermission(),
            )
            if (trackingManager.trackingState.value.isTracking) {
                if (!hasRecordAudioPermission()) {
                    Log.e("SleepTrackingService", "RECORD_AUDIO 권한 없음 — 서비스 재시작 시 포그라운드 전환 불가")
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!startForegroundSafely(NOTIFICATION_ID, createNotification(), "sticky_restart")) {
                    // 측정은 이어 갈 수 없지만 백업 알람은 그대로 남아 있다 — 사용자에게 알린다.
                    FallbackGuard.backupWakeAt(this)?.let { WakeAlarmNotifications.postInterruptedNotice(this, it) }
                    stopSelf()
                    return START_NOT_STICKY
                }
                acquireWakeLock()
            }
            return START_STICKY
        }

        when (intent.action) {
            ACTION_START -> {
                if (!hasRecordAudioPermission()) {
                    Log.e("SleepTrackingService", "RECORD_AUDIO 권한 없음 — 수면 측정을 시작할 수 없습니다")
                    trackingManager.notifyPermissionDenied()
                    stopSelf()
                    return START_NOT_STICKY
                }

                notificationText = DEFAULT_NOTIFICATION_TEXT
                notificationStandby = false
                if (!startForegroundSafely(NOTIFICATION_ID, createNotification(), "start")) {
                    trackingManager.notifyPermissionDenied()
                    stopSelf()
                    return START_NOT_STICKY
                }
                Log.d("SleepTrackingService", "startForeground 완료")
                QaLog.log(QaEvent.FGS, "step" to "start_foreground", "action" to "start", "sdk" to android.os.Build.VERSION.SDK_INT)
                acquireWakeLock()

                if (!trackingManager.trackingState.value.isTracking) {
                    val sessionId = intent.getStringExtra(EXTRA_SESSION_ID) ?: return START_STICKY
                    val durationMillis = intent.getLongExtra(EXTRA_DURATION_MILLIS, 480L * 60 * 1000)
                    val musicName = intent.getStringExtra(EXTRA_MUSIC_NAME)
                    trackingManager.performStart(sessionId, durationMillis, musicName)
                }
            }
            ACTION_FINISH -> {
                // ✅ intent extras 우선, 없으면 현재 State에서 fallback
                val currentState = trackingManager.trackingState.value
                val musicName = intent.getStringExtra(EXTRA_MUSIC_NAME) ?: currentState.musicName
                QaLog.log(QaEvent.TRACK_STOP, "sessionId" to currentState.sessionId, "step" to "finish_requested")
                trackingManager.performFinish(musicName)
            }
        }
        return START_STICKY
    }

    /** 서비스 종료 시 웨이크락을 반드시 해제하고 알림을 정리한다. */
    override fun onDestroy() {
        QaLog.log(
            QaEvent.FGS, "step" to "destroy", "pid" to Process.myPid(),
            "isTracking" to trackingManager.trackingState.value.isTracking,
        )
        isRunning = false
        releaseWakeLock()
        runCatching {
            getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        }
        super.onDestroy()
        Log.d("SleepTrackingService", "onDestroy 호출됨, pid=${Process.myPid()}")
    }

    /** 사용자가 앱 task를 스와이프로 제거했을 때, 측정 중도 알람 대기 중도 아니면 서비스도 함께 종료한다. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val state = trackingManager.trackingState.value
        QaLog.log(QaEvent.FGS, "step" to "task_removed", "isTracking" to state.isTracking, "standby" to state.isAlarmStandby)
        if (!state.isTracking && !state.isAlarmStandby) {
            stopSelf()
        }
    }

    /** 화면이 꺼져도 측정이 멈추지 않도록 부분 웨이크락을 잡는다(최대 8시간, 이미 잡혀 있으면 무시). */
    private fun acquireWakeLock() {
        if(wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SleepTrackingService:WakeLock"
        ).also { it.acquire(8*60*60*1000L) }
    }

    /** 잡고 있던 웨이크락을 해제하고 참조를 비운다. */
    private fun releaseWakeLock() {
        if(wakeLock?.isHeld == true) wakeLock?.release()
        wakeLock = null
    }

    /**
     * startForeground 를 시도하고, 시스템이 막으면 false 를 돌려준다.
     *
     * Android 12+ 는 백그라운드에서의 포그라운드 서비스 시작을 막고
     * (ForegroundServiceStartNotAllowedException), Android 14+ 는 앱이 화면에 없을 때
     * microphone 타입 시작을 SecurityException 으로 거부한다. 프로세스가 죽은 뒤의 sticky 재시작과
     * 알람 백업 경로가 여기에 걸릴 수 있는데, 예전에는 잡지 않아서 앱이 그대로 죽었다.
     */
    private fun startForegroundSafely(id: Int, notification: Notification, reason: String): Boolean =
        try {
            startForeground(id, notification)
            true
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException 은 IllegalStateException 하위 클래스다(API 31+).
            Log.e("SleepTrackingService", "startForeground 거부($reason): ${e.message}")
            QaLog.log(QaEvent.FGS, "step" to "start_foreground_denied", "reason" to reason, "error" to e::class.simpleName)
            false
        } catch (e: SecurityException) {
            Log.e("SleepTrackingService", "startForeground 권한 거부($reason): ${e.message}")
            QaLog.log(QaEvent.FGS, "step" to "start_foreground_denied", "reason" to reason, "error" to e::class.simpleName)
            false
        }

    /** 마이크 권한이 있는지 확인한다 — 이 서비스가 microphone 타입 포그라운드로 선언되어 있어 필수. */
    private fun hasRecordAudioPermission(): Boolean = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    /** 수면 측정 시작 시 표준 헤드업 알림을 표시할 수 있도록 고우선순위 채널을 만든다. */
    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "수면 측정",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "수면 측정 진행 상태"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /**
     * 측정 진행 중(또는 알람 대기 중) 계속 띄워 두는 상시 알림. 탭하면 앱을 연다.
     * 문구는 매니저가 [notificationText]로 바꾸고(분 단위 경과, 저배터리 안내, 알람 대기),
     * setOnlyAlertOnce 라 갱신해도 소리·배너 없이 조용히 바뀐다.
     */
    private fun createNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                putExtra(QaIntentSource.EXTRA, QaIntentSource.SERVICE_NOTIFICATION)
            },
            PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_monochrome)
            .setContentTitle("솜니웨이브")
            .setContentText(notificationText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notificationText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openPending)
        if (notificationStandby) {
            val dismiss = PendingIntent.getBroadcast(
                this,
                NOTIFICATION_ID,
                Intent(this, WakeAlarmDismissReceiver::class.java).apply {
                    action = WakeAlarmDismissReceiver.ACTION_DISMISS
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "알람 끄기", dismiss)
        }
        return builder.build()
    }
}