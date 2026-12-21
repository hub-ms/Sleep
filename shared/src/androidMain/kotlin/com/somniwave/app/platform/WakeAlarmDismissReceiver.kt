package com.somniwave.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.koin.core.context.GlobalContext
import kotlin.time.ExperimentalTime

/**
 * 알림의 "알람 끄기" 액션. 세 군데에서 온다.
 * - 알람 대기 서비스 알림(서비스가 살아 있음): 대기 서비스를 끝낸다.
 * - 백업 울림 알림·측정 중단 안내(서비스 프로세스가 죽어 있음): 울림을 멈추고 백업 예약과 남은
 *   측정 세션 정보를 지운다. 세션 정보를 안 지우면 다음 실행 때 알람이 다시 울린다.
 */
@UnstableApi
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalSettingsApi
@ExperimentalCoroutinesApi
@InternalVoyagerApi
class WakeAlarmDismissReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DISMISS) return
        val serviceAlive = SleepTrackingService.isRunning
        QaLog.log(QaEvent.ALARM_STOP, "path" to "notification_action", "serviceAlive" to serviceAlive)

        if (serviceAlive) {
            // 서비스가 살아 있으면 매니저(Koin 싱글턴)도 이미 만들어져 있다 — 여기서 새로 만들지 않는다.
            GlobalContext.getOrNull()?.getOrNull<AndroidTrackingManager>()?.stopStandbyAlarm()
            return
        }
        WakeAlarmNotifications.cancelAll(context)
        FallbackGuard.clearFallbackRinging(context)
        FallbackGuard.clearStandby(context)
        FallbackGuard.clearActiveSession(context)
        FallbackGuard.markPrimaryAlarmFired(context)
        AndroidWakeAlarmScheduler(context.applicationContext).cancel()
    }

    companion object {
        const val ACTION_DISMISS = "com.somniwave.app.ACTION_DISMISS_WAKE_ALARM"
    }
}
