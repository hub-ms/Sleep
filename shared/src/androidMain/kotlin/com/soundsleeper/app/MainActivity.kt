package com.soundsleeper.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.navigator.CurrentScreen
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.NavigatorDisposeBehavior
import com.russhwolf.settings.ExperimentalSettingsApi
import com.soundsleeper.app.platform.TrackingManager
import com.soundsleeper.app.platform.HomeWidgetRefresher
import com.soundsleeper.app.ui.navigation.QuickStartRequest
import com.soundsleeper.app.ui.navigation.SplashScreen
import com.soundsleeper.app.ui.navigation.TrackingScreen
import com.soundsleeper.app.ui.navigation.WakeUpScreen
import androidx.appcompat.app.AppCompatActivity
import com.kakao.sdk.common.util.Utility
import com.soundsleeper.app.ui.theme.SleepAppTheme
import com.soundsleeper.app.ui.tracking.TrackingViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.koin.android.ext.android.inject
import java.lang.ref.WeakReference
import kotlin.time.ExperimentalTime
import androidx.compose.runtime.LaunchedEffect
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog
import com.soundsleeper.app.platform.QaIntentSource

@UnstableApi
@ExperimentalTime
@ExperimentalMaterial3Api
@ExperimentalCoroutinesApi
@ExperimentalSettingsApi
@InternalVoyagerApi
/**
 * AppCompatActivity 를 쓰는 이유는 하나다 — 언어 즉시 전환.
 *
 * AppCompatDelegate.setApplicationLocales 는 API 33+ 에서는 프레임워크 LocaleManager 로
 * 위임되지만, minSdk 31 이므로 API 31·32 기기는 AppCompat 백포트 경로를 탄다. 그 백포트는
 * AppCompatActivity 의 attachBaseContext 래핑과 델리게이트가 등록된 Activity 재생성으로
 * 동작한다. 예전에는 ComponentActivity 라서 둘 다 없었고, 그래서 그 기기들에서는 설정만
 * 저장되고 화면은 그대로 남았다.
 */
class MainActivity : AppCompatActivity() {
    companion object {
        /** 플랫폼 코드(결제·소셜 로그인 등)가 현재 Activity를 찾을 때 쓰는 약한 참조. */
        var instance: WeakReference<Activity>? = null
    }
    private val trackingViewModel: TrackingViewModel by inject()
    private val trackingManager: TrackingManager by inject()
    override fun onCreate(savedInstanceState: Bundle?) {
        QaLog.log(QaEvent.SCREEN, "name" to "MainActivity", "restored" to (savedInstanceState != null))
        logEntrySource(intent)
        val kakaoKeyHash = Utility.getKeyHash(this)
        Log.d("KakaoKeyHash_SDK", "Kakao SDK KeyHash: $kakaoKeyHash")
        setTheme(R.style.Theme_SoundSleeper)
        super.onCreate(savedInstanceState)
        instance = WeakReference(this)
        handleQuickStart(intent)
        setContent {
            // 🐛 버그 수정 (kill -9 + 백업 알람 테스트로 발견): 여기서는 TrackingViewModel.state가
            // 아니라 TrackingManager.trackingState를 직접 읽는다. TrackingViewModel.state는
            // init { trackingManager.trackingState.collect { ... } } 로 비동기로 동기화되는
            // 자기 자신의 MutableStateFlow(initial=기본값)라서, 백업 알람(WakeAlarmFallbackReceiver
            // → performFallbackWake)이 프로세스를 콜드스타트시키고 그 직후 전체화면 인텐트로
            // MainActivity가 막 뜨는 시점에는 아직 첫 collect가 돌기 전이라 isTracking=false로
            // 읽혀 버린다 — 그 결과 알람이 울리는 중인데도 스플래시/온보딩으로 떨어졌다.
            // TrackingManager.trackingState는 performFallbackWake()가 동기적으로 먼저 세워두는
            // 바로 그 원본 StateFlow라 collectAsStateWithLifecycle의 초기값(.value)부터 정확하다.
            val uiState by trackingManager.trackingState.collectAsStateWithLifecycle()
            SleepAppTheme {

                val startScreen = remember {
                    if (uiState.isAlarmTriggered) {
                        // 기상 알람이 이미 울리고 있는 상태로 떠난 경우(백업 경로 포함) —
                        // 측정 화면이 아니라 알람을 끌 수 있는 기상 화면으로 바로 보낸다.
                        WakeUpScreen
                    } else if (uiState.isTracking) {
                        TrackingScreen(
                            durationMillis = uiState.durationMillis,
                            sessionId = uiState.sessionId ?: ""
                        )
                    } else {
                        // 온보딩이 아니라 스플래시로 시작한다. 로그인 상태가 정해지기 전에
                        // 온보딩을 먼저 띄우면 이미 로그인한 사용자에게 그 화면이 한 번
                        // 번쩍이고 지나간다.
                        SplashScreen
                    }
                }
                Navigator(
                    screen = startScreen,
                    disposeBehavior = NavigatorDisposeBehavior(
                        disposeNestedNavigators = false,
                        disposeSteps = false
                    )
                ) { navigator ->
                    // 화면 진입마다 한 줄(SCREEN). release 는 proguard 의 Screen keepnames 로 이름이 보존된다.
                    LaunchedEffect(navigator.lastItem) {
                        QaLog.log(
                            QaEvent.SCREEN,
                            "name" to navigator.lastItem::class.simpleName,
                            "depth" to navigator.size,
                        )
                    }
                    CurrentScreen()
                }
            }
        }
    }

    /** 앱이 백그라운드로 갈 때 홈 화면 위젯을 갱신한다(방금 끝낸 측정·삭제한 리포트를 바로 반영). */
    override fun onStop() {
        super.onStop()
        HomeWidgetRefresher.refresh(this)
    }

    /** 앱이 이미 떠 있는 상태에서 위젯 버튼으로 다시 열렸을 때도 빠른 시작을 처리한다(singleTop). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        logEntrySource(intent)
        handleQuickStart(intent)
    }

    /** 알림·위젯으로 들어온 경우 진입 경로를 남긴다(NOTIFY01-07). */
    private fun logEntrySource(intent: Intent?) {
        val source = intent?.getStringExtra(QaIntentSource.EXTRA) ?: when {
            intent?.getBooleanExtra(QuickStartRequest.EXTRA_QUICK_START_SLEEP, false) == true -> "widget_quick_start"
            else -> null
        } ?: return
        QaLog.log(QaEvent.NOTI_OPEN, "source" to source)
    }

    /**
     * 위젯의 "수면 시작"으로 열린 인텐트면 [QuickStartRequest]에 요청을 남긴다.
     * 실제 측정 시작(권한 확인 포함)은 로그인 판정이 끝나 HomeScreen이 뜬 뒤 그쪽에서 한다.
     * 같은 인텐트가 화면 회전 등으로 다시 처리되지 않도록 extra를 지운다.
     */
    private fun handleQuickStart(intent: Intent?) {
        if (intent?.getBooleanExtra(QuickStartRequest.EXTRA_QUICK_START_SLEEP, false) == true) {
            intent.removeExtra(QuickStartRequest.EXTRA_QUICK_START_SLEEP)
            QuickStartRequest.request()
        }
    }
}
