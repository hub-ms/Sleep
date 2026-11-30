package com.soundsleeper.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.soundsleeper.app.android.R
import com.soundsleeper.app.domain.premium.PremiumGate
import com.soundsleeper.app.domain.repository.SleepAdviceRepository
import com.soundsleeper.app.domain.repository.SleepSessionRepository
import com.soundsleeper.app.ui.navigation.QuickStartRequest
import com.soundsleeper.app.ui.widget.SleepWidgetSummary
import com.soundsleeper.app.ui.widget.SleepWidgetSummaryFormatter
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.time.Clock

/**
 * 홈 화면 위젯 "솜니웨이브 수면".
 *
 * 최근 수면 기록 요약(프리미엄이면 서버 브리핑 문장)과 "수면 시작" 버튼을 보여준다.
 * 버튼은 [SleepWidgetHelper.createQuickStartIntent]로 앱을 열고, 앱은 홈 화면에서
 * 평소 "수면 시작" 버튼과 같은 경로(권한 확인 → 측정 시작)를 탄다.
 *
 * 갱신 시점: 시스템 주기(`sleep_widget_info.xml`의 updatePeriodMillis, 30분)와, 앱이
 * 백그라운드로 갈 때 MainActivity가 보내는 갱신 브로드캐스트(측정 종료·리포트 삭제 직후 반영).
 */
class SleepWidgetProvider : AppWidgetProvider(), KoinComponent {

    private val sleepSessionRepository: SleepSessionRepository by inject()
    private val sleepAdviceRepository: SleepAdviceRepository by inject()
    private val premiumGate: PremiumGate by inject()

    /** 위젯 갱신 요청. 데이터 조회가 끝날 때까지 브로드캐스트를 살려 두려고 goAsync()를 쓴다. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        scope.launch {
            try {
                val summary = loadSummary()
                appWidgetIds.forEach { id ->
                    appWidgetManager.updateAppWidget(id, buildViews(context, summary))
                }
            } catch (e: Exception) {
                Napier.w("위젯 갱신 실패: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }

    /**
     * 위젯에 쓸 데이터를 모아 문구로 바꾼다. 브리핑은 네트워크를 타므로 시간 제한을 두고,
     * 늦거나 실패하면 저장소가 돌려주는 마지막 캐시(또는 null)를 쓴다.
     */
    private suspend fun loadSummary(): SleepWidgetSummary {
        val latest = sleepSessionRepository.getLatestSession()
        val isPremium = premiumGate.isPremium.value
        val briefing = if (isPremium) {
            withTimeoutOrNull(BRIEFING_TIMEOUT_MS) { sleepAdviceRepository.getBriefing() }
        } else {
            null
        }
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        return SleepWidgetSummaryFormatter.summarize(latest, briefing, isPremium, today)
    }

    /** 문구와 버튼 동작을 레이아웃에 채운다. 위젯 전체를 눌러도 앱이 열린다. */
    private fun buildViews(context: Context, summary: SleepWidgetSummary): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_sleep).apply {
            setTextViewText(R.id.widget_headline, summary.headline)
            setTextViewText(R.id.widget_detail, summary.detail)
            setOnClickPendingIntent(
                R.id.widget_start_button,
                PendingIntent.getActivity(
                    context,
                    REQUEST_QUICK_START,
                    SleepWidgetHelper.createQuickStartIntent(context),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(
                    context,
                    REQUEST_OPEN_APP,
                    SleepWidgetHelper.createOpenAppIntent(context),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }

    private companion object {
        /** 위젯 갱신 작업용 스코프. 브로드캐스트 수명과 무관하게 goAsync()가 끝날 때까지만 일한다. */
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** 브리핑 API를 기다리는 최대 시간. goAsync()의 처리 시간 제한(약 10초)보다 짧아야 한다. */
        const val BRIEFING_TIMEOUT_MS = 5_000L

        const val REQUEST_QUICK_START = 1001
        const val REQUEST_OPEN_APP = 1002
    }
}

/**
 * 위젯 버튼이 여는 인텐트를 만드는 도우미.
 *
 * MainActivity 클래스를 직접 참조하지 않고 런처 인텐트를 쓴다 — MainActivity는 여러 실험적 API
 * opt-in 어노테이션이 붙어 있어, 다른 모듈에서 참조하면 그 opt-in을 모두 전파해야 한다.
 */
object SleepWidgetHelper {

    /**
     * "수면 시작" 버튼: 앱을 열면서 홈 화면이 바로 측정을 시작하도록 표시를 붙인다.
     * 앱이 이미 떠 있으면 CLEAR_TOP + SINGLE_TOP으로 기존 MainActivity의 onNewIntent에 전달된다.
     */
    fun createQuickStartIntent(context: Context): Intent =
        createOpenAppIntent(context).apply {
            putExtra(QuickStartRequest.EXTRA_QUICK_START_SLEEP, true)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

    /** 위젯 본문 탭: 앱을 그냥 연다(이미 떠 있으면 마지막 화면으로 돌아간다). */
    fun createOpenAppIntent(context: Context): Intent =
        (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
