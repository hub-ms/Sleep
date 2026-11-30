package com.soundsleeper.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
 * [AndroidWakeAlarmScheduler]가 예약한 백업 알람이 실제로 fire됐을 때 받는다. 여기까지
 * 온다는 것 자체가 정상 경로(측정 서비스의 1초 폴링 루프)가 죽어 있었다는 뜻이다.
 *
 * Koin을 거치지 않는다 — Koin을 거치면 AndroidTrackingManager 싱글턴이 만들어지고
 * 그 init의 checkForInterruptedSession()이 복구하려는 세션 데이터를 먼저 지워버린다.
 * 그래서 [FallbackGuard.markFallbackHandling]을 가장 먼저(Koin 생성보다 먼저) 기록해
 * 그 경쟁을 막는다.
 */
@UnstableApi
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalSettingsApi
@ExperimentalCoroutinesApi
@InternalVoyagerApi
class WakeAlarmFallbackReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FALLBACK_WAKE) return
        val expectedSessionId = intent.getStringExtra(EXTRA_SESSION_ID)

        val snapshot = FallbackGuard.peekActiveSession(context)
        when (
            decideFallbackWake(
                hasActiveSession = snapshot != null,
                actualSessionId = snapshot?.sessionId,
                expectedSessionId = expectedSessionId,
                primaryAlarmFired = FallbackGuard.wasPrimaryAlarmFired(context),
            )
        ) {
            FallbackWakeDecision.SESSION_MISMATCH -> {
                QaLog.log(
                    QaEvent.ALARM_SKIP, "path" to "fallback", "reason" to "session_mismatch",
                    "expected" to expectedSessionId, "actual" to snapshot?.sessionId,
                )
                Log.d(
                    "WakeAlarmFallbackReceiver",
                    "세션이 이미 종료/교체됨 — 묵은 알람으로 보고 무시 (expected=$expectedSessionId, actual=${snapshot?.sessionId})"
                )
                return
            }

            FallbackWakeDecision.PRIMARY_ALREADY_FIRED -> {
                QaLog.log(QaEvent.ALARM_SKIP, "path" to "fallback", "reason" to "primary_already_fired", "sessionId" to expectedSessionId)
                Log.d("WakeAlarmFallbackReceiver", "정상 경로가 이미 울렸음 — 백업 무시")
                return
            }

            FallbackWakeDecision.HANDLE -> Unit
        }
        checkNotNull(snapshot)

        // Koin이 AndroidTrackingManager를 만들기 전에 먼저 마킹한다(순서 보장이 핵심).
        FallbackGuard.markFallbackHandling(context, snapshot.sessionId)

        Log.w(
            "WakeAlarmFallbackReceiver",
            "백업 알람 fire — 서비스 프로세스가 죽어 있었던 것으로 보임. sessionId=${snapshot.sessionId}"
        )

        val serviceIntent = Intent(context, SleepTrackingService::class.java).apply {
            action = SleepTrackingService.ACTION_FALLBACK_WAKE
            putExtra(SleepTrackingService.EXTRA_SESSION_ID, snapshot.sessionId)
            putExtra(SleepTrackingService.EXTRA_MUSIC_NAME, snapshot.musicName)
            putExtra(EXTRA_START_TIME_MILLIS, snapshot.startTimeMillis)
            putExtra(EXTRA_DURATION_MINUTES, snapshot.duration)
        }
        context.startForegroundService(serviceIntent)
    }

    companion object {
        const val ACTION_FALLBACK_WAKE = "com.soundsleeper.app.ACTION_FALLBACK_WAKE"
        const val EXTRA_SESSION_ID = "EXTRA_SESSION_ID"
        const val EXTRA_START_TIME_MILLIS = "EXTRA_START_TIME_MILLIS"
        const val EXTRA_DURATION_MINUTES = "EXTRA_DURATION_MINUTES"
    }
}
