package com.somniwave.app.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlin.time.ExperimentalTime
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

/**
 * 기상 알람 백업 예약. 측정 서비스(또는 알람 대기 서비스)의 1초 폴링 루프가 정상 경로이고,
 * 이 예약은 그 루프가 멈췄을 때만 [WakeAlarmFallbackReceiver]를 깨운다.
 *
 * 알람 및 리마인더 권한이 허용된 경우 `setAlarmClock()`으로 정확한 예약을 하고, 권한이
 * 취소되었거나 허용되지 않은 예외 상황에서는 `setAndAllowWhileIdle()` 체크포인트 체인으로
 * 안전하게 대체한다. 부정확 알람은 남은 시간에 비례해 늦어질 수 있어 리시버가 깨어날 때마다
 * [armNext]로 다음 체크포인트를 다시 예약한다.
 */
@UnstableApi
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalSettingsApi
@ExperimentalCoroutinesApi
@InternalVoyagerApi
class AndroidWakeAlarmScheduler(private val context: Context) : WakeAlarmScheduler {

    override fun schedule(sessionId: String, triggerAtMillis: Long) {
        FallbackGuard.resetPrimaryAlarmFired(context)
        FallbackGuard.clearFallbackHandling(context)
        FallbackGuard.clearFallbackRinging(context)
        FallbackGuard.setBackupTarget(context, sessionId, triggerAtMillis)
        val triggerAt = armNext(context) ?: return
        val exact = canScheduleExactAlarms(context)
        QaLog.log(
            QaEvent.ALARM_SCHEDULE, "kind" to "wake_backup", "sessionId" to sessionId,
            "wakeAt" to triggerAtMillis, "triggerAt" to triggerAt, "exact" to exact,
            "inMin" to (triggerAtMillis - System.currentTimeMillis()) / 60_000,
        )
    }

    override fun cancel() {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context))
        FallbackGuard.clearBackupTarget(context)
        QaLog.log(QaEvent.ALARM_CANCEL, "kind" to "wake_backup")
    }

    companion object {
        private const val REQUEST_CODE = 4001

        /**
         * 저장된 백업 목표([FallbackGuard.backupWakeAt])로 다음 체크포인트를 건다. 목표가 없으면
         * (취소됨) 아무것도 하지 않고 null. 리시버·재부팅 리시버도 이 함수로 다시 건다.
         */
        fun armNext(context: Context, nowMillis: Long = System.currentTimeMillis()): Long? {
            val wakeAt = FallbackGuard.backupWakeAt(context) ?: return null
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            val pi = pendingIntent(context)
            val canExact = canScheduleExactAlarms(context)
            // 정확 알람 권한이 있으면 목표 시각에 직접 예약하고, 없을 때만 Doze 허용 체크포인트를 사용한다.
            val triggerAt = if (canExact) wakeAt else nextBackupTrigger(nowMillis, wakeAt)

            if (canExact) {
                val showIntent = Intent(context, com.somniwave.app.MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                val showPending = PendingIntent.getActivity(
                    context, 0, showIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showPending), pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }

            QaLog.log(
                QaEvent.ALARM_SCHEDULE, "kind" to "wake_backup_checkpoint",
                "wakeAt" to wakeAt, "triggerAt" to triggerAt, "exact" to canExact, "inMin" to (triggerAt - nowMillis) / 60_000,
            )
            return triggerAt
        }

        /**
         * 백업 리시버를 깨우는 PendingIntent. 동시에 활성인 알람은 하나뿐이라 고정 request code 로
         * 항상 덮어쓴다. 세션 ID 는 extra 대신 [FallbackGuard.backupSessionId]에서 읽는다.
         */
        private fun canScheduleExactAlarms(context: Context): Boolean {
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return true
            return runCatching { context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms() }
                .getOrDefault(false)
        }

        private fun pendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, WakeAlarmFallbackReceiver::class.java).apply {
                action = WakeAlarmFallbackReceiver.ACTION_FALLBACK_WAKE
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
