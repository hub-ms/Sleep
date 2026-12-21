package com.somniwave.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.koin.core.context.GlobalContext
import kotlin.time.ExperimentalTime

@UnstableApi
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalSettingsApi
@ExperimentalCoroutinesApi
@InternalVoyagerApi
class WakeAlarmFallbackReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FALLBACK_WAKE) return
        val now = System.currentTimeMillis()
        val wakeAt = FallbackGuard.backupWakeAt(context) ?: run {
            QaLog.log(QaEvent.ALARM_SKIP, "path" to "fallback", "reason" to "no_backup_target")
            return
        }
        val serviceAlive = SleepTrackingService.isRunning
        val standbyWakeAt = FallbackGuard.standbyWakeAt(context)
        val snapshot = FallbackGuard.peekActiveSession(context)

        if (!isBackupWakeDue(now, wakeAt)) {
            AndroidWakeAlarmScheduler.armNext(context, now)
            val heartbeatFresh = isHeartbeatFresh(now, FallbackGuard.lastHeartbeat(context))
            if (!serviceAlive && !heartbeatFresh && (snapshot != null || standbyWakeAt != null) &&
                FallbackGuard.markInterruptedNoticeShown(context)
            ) {
                WakeAlarmNotifications.postInterruptedNotice(context, wakeAt)
                QaLog.log(QaEvent.RECOVER, "result" to "interrupted_notice", "wakeAt" to wakeAt)
            }
            return
        }

        val expectedSessionId = FallbackGuard.backupSessionId(context)
        when (
            decideFallbackWake(
                hasActiveSession = snapshot != null,
                actualSessionId = snapshot?.sessionId,
                expectedSessionId = expectedSessionId,
                primaryAlarmFired = FallbackGuard.wasPrimaryAlarmFired(context),
                standbyActive = standbyWakeAt != null,
            )
        ) {
            FallbackWakeDecision.SESSION_MISMATCH -> {
                QaLog.log(
                    QaEvent.ALARM_SKIP, "path" to "fallback", "reason" to "session_mismatch",
                    "expected" to expectedSessionId, "actual" to snapshot?.sessionId,
                )
                FallbackGuard.clearBackupTarget(context)
                return
            }

            FallbackWakeDecision.PRIMARY_ALREADY_FIRED -> {
                QaLog.log(QaEvent.ALARM_SKIP, "path" to "fallback", "reason" to "primary_already_fired", "sessionId" to expectedSessionId)
                FallbackGuard.clearBackupTarget(context)
                return
            }

            FallbackWakeDecision.HANDLE -> Unit
        }

        val pm = context.getSystemService(PowerManager::class.java)
        val receiverWakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SomniWave:WakeAlarmFallbackReceiver"
        )?.apply { acquire(30_000L) }

        try {
            QaLog.log(
                QaEvent.ALARM_FIRE, "path" to "fallback", "sessionId" to expectedSessionId,
                "scheduledAt" to wakeAt, "firedAt" to now, "deltaSec" to (now - wakeAt) / 1000,
                "serviceAlive" to serviceAlive, "standby" to (standbyWakeAt != null),
            )
            FallbackGuard.clearBackupTarget(context)

            if (serviceAlive) {
                val manager = GlobalContext.getOrNull()?.getOrNull<AndroidTrackingManager>()
                if (manager != null) {
                    manager.ringFromBackup()
                    WakeAlarmNotifications.postBackupRing(context)
                    return
                }
            }
            FallbackGuard.markFallbackRinging(context)
            WakeAlarmNotifications.postBackupRing(context)
            Log.w("WakeAlarmFallbackReceiver", "서비스 없이 백업 울림(알림 채널 사운드). wakeAt=$wakeAt")
        } finally {
            if (receiverWakeLock?.isHeld == true) {
                runCatching { receiverWakeLock.release() }
            }
        }
    }

    companion object {
        const val ACTION_FALLBACK_WAKE = "com.somniwave.app.ACTION_FALLBACK_WAKE"
    }
}
