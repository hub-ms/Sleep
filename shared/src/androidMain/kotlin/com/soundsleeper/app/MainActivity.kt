package com.soundsleeper.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.navigator.CurrentScreen
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.NavigatorDisposeBehavior
import com.russhwolf.settings.ExperimentalSettingsApi
import com.soundsleeper.app.util.InAppReviewLauncher
import com.soundsleeper.app.platform.TrackingManager
import com.soundsleeper.app.ui.auth.AuthContract
import com.soundsleeper.app.ui.auth.AuthViewModel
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
        var instance: WeakReference<Activity>? = null
    }
    private val trackingViewModel: TrackingViewModel by inject()
    private val authViewModel: AuthViewModel by inject()
    private val trackingManager: TrackingManager by inject()
    override fun onCreate(savedInstanceState: Bundle?) {
        val kakaoKeyHash = Utility.getKeyHash(this)
        Log.d("KakaoKeyHash_SDK", "Kakao SDK KeyHash: $kakaoKeyHash")
        setTheme(R.style.Theme_SoundSleeper)
        super.onCreate(savedInstanceState)
        instance = WeakReference(this)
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
                ) {
                    CurrentScreen()
                }
            }
            LaunchedEffect(Unit) {
                authViewModel.effect.collect { effect ->
                    when (effect) {
                        AuthContract.Effect.LaunchInAppReview -> {
                            InAppReviewLauncher.launch(this@MainActivity)
                        }
                        else -> {}
                    }
                }
            }
        }
    }


    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { uri ->
            Log.d("MainActivity", "onNewIntent: $uri")
        }
    }
}