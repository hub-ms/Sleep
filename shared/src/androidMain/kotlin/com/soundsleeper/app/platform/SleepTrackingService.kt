package com.soundsleeper.app.platform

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.soundsleeper.app.MainActivity
import com.soundsleeper.app.R
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.time.ExperimentalTime
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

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
        /** 알림 "측정 종료" 버튼의 PendingIntent requestCode. 화면 열기(0)와 겹치지 않게 따로 둔다. */
        private const val REQUEST_CODE_FINISH = 1001
        /** [WakeAlarmFallbackReceiver]가 백업 알람 fire 시 보내는 액션 — 정상 경로가 죽어 있었을 때만 탄다. */
        const val ACTION_FALLBACK_WAKE = "ACTION_FALLBACK_WAKE"
        const val EXTRA_SESSION_ID = "EXTRA_SESSION_ID"
        const val EXTRA_DURATION_MILLIS = "EXTRA_DURATION_MILLIS"
        const val EXTRA_MUSIC_NAME = "EXTRA_MUSIC_NAME"
        const val EXTRA_START_TIME_MILLIS = "EXTRA_START_TIME_MILLIS"
        const val EXTRA_DURATION_MINUTES = "EXTRA_DURATION_MINUTES"

        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "sleep_tracking_channel"
        /** 기상 알람 전용 채널 — 수면측정 채널(IMPORTANCE_LOW, 소리 없음)과 달리 전체화면 인텐트로 깨운다. */
        const val ALARM_NOTIFICATION_ID = 1002
        const val ALARM_CHANNEL_ID = "wake_alarm_channel"
    }

    /** 서비스가 처음 생성될 때 알림 채널을 만들고, 트래킹 매니저에게 알림 갱신/종료 콜백을 등록한다. */
    override fun onCreate() {
        super.onCreate()
        QaLog.log(QaEvent.FGS, "step" to "create", "pid" to Process.myPid())
        createNotificationChannel()
        createAlarmNotificationChannel()
        trackingManager.attachCallbacks(
            onNotificationUpdate = { text ->
                notificationManager.notify(NOTIFICATION_ID, createNotification(text))
            },
            onRequestStopForeground = {
                Log.d("SleepTrackingService", "onRequestStopForeground 콜백 호출됨")  // ⭐ 추가
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        )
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
                if (!startForegroundSafely(NOTIFICATION_ID, createNotification("수면 측정 중.."), "sticky_restart")) {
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

                if (!startForegroundSafely(NOTIFICATION_ID, createNotification("수면 측정 중.."), "start")) {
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
            ACTION_FALLBACK_WAKE -> {
                val sessionId = intent.getStringExtra(EXTRA_SESSION_ID) ?: return START_NOT_STICKY
                val musicName = intent.getStringExtra(EXTRA_MUSIC_NAME)
                val startTimeMillis = intent.getLongExtra(EXTRA_START_TIME_MILLIS, 0L)
                val durationMinutes = intent.getIntExtra(EXTRA_DURATION_MINUTES, 0)

                if (!hasRecordAudioPermission()) {
                    // foregroundServiceType="microphone"로 선언돼 있어 권한 없이는
                    // startForeground()를 호출할 수 없다 — 알림이라도 울려 안내한다.
                    Log.e("SleepTrackingService", "RECORD_AUDIO 권한 없음 — 백업 알람을 포그라운드로 못 띄움")
                    QaLog.log(QaEvent.ALARM_SKIP, "sessionId" to sessionId, "reason" to "fallback_no_mic_permission")
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!startForegroundSafely(ALARM_NOTIFICATION_ID, createAlarmNotification(), "fallback_wake")) {
                    // 포그라운드 전환이 막혀도 기상 알림만큼은 띄워 사용자를 깨운다.
                    notificationManager.notify(ALARM_NOTIFICATION_ID, createAlarmNotification())
                    stopSelf()
                    return START_NOT_STICKY
                }
                acquireWakeLock()
                trackingManager.performFallbackWake(sessionId, musicName, startTimeMillis, durationMinutes)
            }
        }
        return START_STICKY
    }

    /** 서비스 종료 시 웨이크락을 반드시 해제한다(안 하면 배터리를 계속 붙잡는다). */
    override fun onDestroy() {
        QaLog.log(
            QaEvent.FGS, "step" to "destroy", "pid" to Process.myPid(),
            "isTracking" to trackingManager.trackingState.value.isTracking,
        )
        releaseWakeLock()
        super.onDestroy()
        Log.d("SleepTrackingService", "onDestroy 호출됨, pid=${Process.myPid()}")
    }

    /** 사용자가 앱 task를 스와이프로 제거했을 때, 측정 중이 아니면 서비스도 함께 종료한다. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        QaLog.log(QaEvent.FGS, "step" to "task_removed", "isTracking" to trackingManager.trackingState.value.isTracking)
        if (!trackingManager.trackingState.value.isTracking) {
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

    /** "수면 측정" 알림 채널을 생성한다(중요도 낮음 — 소리/진동 없이 조용히 상태만 표시). */
    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "수면 측정",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "수면 측정 진행 상태"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /**
     * 기상 알람 전용 채널 — 위 측정 채널과 달리 IMPORTANCE_HIGH로, 잠금화면 위에서도
     * 전체화면으로 깨울 수 있어야 한다(백업 경로로 울릴 때는 화면 안 UI가 아직 없다).
     */
    private fun createAlarmNotificationChannel() {
        val channel = NotificationChannel(
            ALARM_CHANNEL_ID,
            "기상 알람",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "설정한 기상 시각에 울리는 알람"
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /**
     * 백업 경로로 기상 알람이 울릴 때 띄우는 알림. 전체화면 인텐트로 MainActivity를
     * 잠금화면 위에서도 자동으로 열어, 사용자가 알림을 직접 탭하지 않아도 기상 화면이
     * 뜨게 한다(실제 알람시계 앱들과 같은 방식).
     */
    private fun createAlarmNotification(): Notification {
        val fullScreenPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                // 측정·기상 알림이 requestCode 0 을 공유하므로 출처는 하나로 묶어 남긴다.
                putExtra(QaIntentSource.EXTRA, QaIntentSource.SERVICE_NOTIFICATION)
            },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sleep)
            .setContentTitle("기상 시간이에요")
            .setContentText("탭해서 알람을 끄세요")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .build()
    }

    /** 측정 진행 중 계속 띄워 두는 상시 알림을 만든다. 탭하면 앱을 열고, 종료 버튼은 ACTION_FINISH를 보낸다. */
    private fun createNotification(contentText: String): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                // 측정·기상 알림이 requestCode 0 을 공유하므로 출처는 하나로 묶어 남긴다.
                putExtra(QaIntentSource.EXTRA, QaIntentSource.SERVICE_NOTIFICATION)
            },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sleep)
            .setContentTitle("수면 측정")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openPending)
            // 알림창에서도 바로 측정을 끝낼 수 있게 한다. 앱 화면의 종료 버튼과 같은 ACTION_FINISH 경로다.
            .addAction(
                0,
                "측정 종료",
                PendingIntent.getService(
                    this,
                    REQUEST_CODE_FINISH,
                    Intent(this, SleepTrackingService::class.java).setAction(ACTION_FINISH),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
    }
}