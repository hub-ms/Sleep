package com.soundsleeper.app.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlin.time.ExperimentalTime
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

/**
 * 기상 알람 백업 예약. 측정 서비스 프로세스가 죽어도 OS가 [WakeAlarmFallbackReceiver]를
 * 깨우도록 [AlarmManager]에 등록한다.
 *
 * 트리거 시각에 5초(GRACE_MILLIS) 여유를 둔다 — 정상 경로([AndroidTrackingManager]의
 * 1초 폴링 루프)가 항상 이 시각보다 먼저 알람을 울리고 이 예약을 취소하게 해서, 프로세스가
 * 살아있는 보통의 경우에는 백업이 절대 울리지 않게 한다. 진짜 죽었을 때만 이 5초만큼
 * 늦게 울린다.
 */
@UnstableApi
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalSettingsApi
@ExperimentalCoroutinesApi
@InternalVoyagerApi
class AndroidWakeAlarmScheduler(private val context: Context) : WakeAlarmScheduler {

    private val alarmManager by lazy { context.getSystemService(AlarmManager::class.java) }

    override fun schedule(sessionId: String, triggerAtMillis: Long) {
        FallbackGuard.resetPrimaryAlarmFired(context)
        FallbackGuard.clearFallbackHandling(context)

        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        val triggerAt = triggerAtMillis + GRACE_MILLIS
        val pending = pendingIntent(sessionId)

        if (canExact) {
            // 알람시계 카테고리 전용 API라 Doze/배터리 최적화의 영향을 받지 않는다.
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAt, pending),
                pending
            )
        } else {
            // 권한이 없으면 크래시 대신 부정확한 알람으로 격하한다(최대 몇 분~15분 오차 감수).
            Log.w("AndroidWakeAlarmScheduler", "SCHEDULE_EXACT_ALARM 권한 없음 — 부정확 알람으로 대체")
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
        QaLog.log(
            QaEvent.ALARM_SCHEDULE, "kind" to "wake_backup", "sessionId" to sessionId,
            "wakeAt" to triggerAtMillis, "triggerAt" to triggerAt, "exact" to canExact,
            "inMin" to (triggerAtMillis - System.currentTimeMillis()) / 60_000,
        )
    }

    override fun cancel() {
        alarmManager.cancel(pendingIntent(sessionId = ""))
        QaLog.log(QaEvent.ALARM_CANCEL, "kind" to "wake_backup")
    }

    /** 백업 알람 리시버를 깨우는 PendingIntent. 세션 ID를 extra로 싣는다. */
    private fun pendingIntent(sessionId: String): PendingIntent {
        val intent = Intent(context, WakeAlarmFallbackReceiver::class.java).apply {
            action = WakeAlarmFallbackReceiver.ACTION_FALLBACK_WAKE
            putExtra(WakeAlarmFallbackReceiver.EXTRA_SESSION_ID, sessionId)
        }
        // 세션마다 새 PendingIntent를 만들 필요가 없다 — 동시에 활성 세션은 하나뿐이라
        // 고정 request code + FLAG_UPDATE_CURRENT로 항상 최신 인텐트로 덮어쓴다.
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val REQUEST_CODE = 4001
        private const val GRACE_MILLIS = 5_000L
    }
}
