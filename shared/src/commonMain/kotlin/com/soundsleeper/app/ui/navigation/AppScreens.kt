@file:OptIn(ExperimentalStdlibApi::class)

package com.soundsleeper.app.ui.navigation
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.soundsleeper.app.platform.rememberPermissionHandler
import com.soundsleeper.app.enum_.PermissionType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.soundsleeper.app.ui.tracking.WakeUpContent
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.russhwolf.settings.ExperimentalSettingsApi
import com.soundsleeper.app.ui.setting.AccountSettingContent
import com.soundsleeper.app.ui.setting.SettingContent
import com.soundsleeper.app.ui.alarm.AlarmContract
import com.soundsleeper.app.ui.alarm.AlarmViewModel
import com.soundsleeper.app.ui.auth.AuthContract
import com.soundsleeper.app.ui.auth.AuthViewModel
import com.soundsleeper.app.ui.auth.SignUpLoadingContent
import com.soundsleeper.app.ui.auth.WithdrawStep
import com.soundsleeper.app.ui.home.HomeContent
import com.soundsleeper.app.ui.home.HomeContract
import com.soundsleeper.app.ui.home.HomeViewModel
import com.soundsleeper.app.ui.home.HomeTab
import com.soundsleeper.app.ui.home.MusicListContent
import com.soundsleeper.app.ui.music.MusicContract
import com.soundsleeper.app.ui.music.MusicViewModel
import com.soundsleeper.app.ui.onboarding.OnboardingContent
import com.soundsleeper.app.ui.onboarding.OnboardingSurveyContent
import com.soundsleeper.app.ui.onboarding.SignUpContent
import com.soundsleeper.app.ui.onboarding.SplashContent
import com.soundsleeper.app.util.MusicRecommendationRules
import com.soundsleeper.app.util.PreferencesKeys
import com.soundsleeper.app.util.SleepAdviceAnalyzer
import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.enum_.LegalType
import org.koin.compose.koinInject
import com.soundsleeper.app.ui.paywall.PaywallContract
import com.soundsleeper.app.ui.paywall.PaywallContent
import com.soundsleeper.app.ui.paywall.PaywallViewModel
import com.soundsleeper.app.ui.report.ReportContent
import com.soundsleeper.app.ui.report.ReportContract
import com.soundsleeper.app.ui.report.ReportViewModel
import com.soundsleeper.app.ui.alarm.SleepSettingContent
import com.soundsleeper.app.ui.home.CustomBottomTabBar
import com.soundsleeper.app.ui.setting.WithdrawalReasonContent
import com.soundsleeper.app.ui.setting.WithdrawAlternative
import com.soundsleeper.app.ui.setting.WithdrawalConfirmDetailContent
import com.soundsleeper.app.ui.setting.ChatViewModel
import com.soundsleeper.app.ui.component.CustomDialog
import com.soundsleeper.app.ui.component.DialogAction
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.battery_optimization_dialog_confirm
import com.soundsleeper.app.resources.battery_optimization_dialog_message
import com.soundsleeper.app.resources.battery_optimization_dialog_title
import com.soundsleeper.app.resources.common_close
import com.soundsleeper.app.resources.common_confirm_short
import com.soundsleeper.app.resources.tracking_interrupted_session_title
import com.soundsleeper.app.resources.tracking_interrupted_session_message
import org.jetbrains.compose.resources.stringResource
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.tracking.TrackingContent
import com.soundsleeper.app.ui.tracking.TrackingContract
import com.soundsleeper.app.ui.tracking.TrackingViewModel
import com.soundsleeper.app.ui.onboarding.PermissionViewModel
import com.soundsleeper.app.ui.setting.LegalContent
import com.soundsleeper.app.ui.setting.LegalViewModel
import com.soundsleeper.app.ui.setting.AppInfoContent
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.domain.premium.PremiumGate
import com.soundsleeper.app.ui.setting.ProgressViewModel
import com.soundsleeper.app.ui.setting.SettingContract
import com.soundsleeper.app.ui.setting.SettingViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.core.parameter.parametersOf
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime

@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
object OnboardingScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        // 가치 제안만 담당한다. 로그인은 설문·진단 결과를 거친 뒤 SignUpScreen 이 맡는다.
        OnboardingContent(
            onStartSurvey = { navigator.push(OnboardingSurveyScreen) },
            // 설문까지 함께 건너뛴다 — 설문 화면에는 더 이상 자체 건너뛰기가 없다.
            onSkip = { navigator.push(SignUpScreen) }
        )
    }
}

/**
 * 온보딩 설문. 답은 로컬에만 저장한다. 건너뛰기는 앞 화면(가치 제안)에만 있다.
 */
@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
object OnboardingSurveyScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val settings = koinInject<ObservableSettings>()
        OnboardingSurveyContent(
            onFinish = { answers ->
                // 문항당 답이 여러 개일 수 있어 쉼표로 이어 붙여 저장한다.
                // (ObservableSettings 는 문자열 집합을 그대로 담지 못한다.)
                answers.forEach { (key, value) ->
                    settings.putString(
                        PreferencesKeys.Onboarding.surveyAnswerKey(key),
                        value.joinToString(",")
                    )
                }
                // 예전에는 여기서 답을 동물 유형으로 바꿔 두고 가입 화면이 그 카드를 띄웠지만,
                // 그 기능은 제품에서 빠졌다. 설문 답은 지금은 저장만 하고 읽어서 쓰는 곳이
                // 없다(추천·기본값 설정에 나중에 쓸 수 있다).
                navigator.push(SignUpScreen)
            },
            // 설문 중간에 들어온 사용자도 가치 제안 화면으로 돌아가지 않고 바로 건너뛸 수
            // 있게 한다 — 가치 제안 화면의 건너뛰기(위 OnboardingScreen)와 같은 목적지.
            onSkip = { navigator.push(SignUpScreen) }
        )
    }
}

/** 가입/로그인. 예전에는 온보딩 페이저 마지막 장에 얹혀 있었다. */
@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
object SignUpScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState by authViewModel.state.collectAsState()
        SignUpContent(
            authState = authState,
            onGuestLogin = { authViewModel.sendIntent(AuthContract.Intent.GuestLoginClicked) },
            onSocialLogin = { authViewModel.sendIntent(AuthContract.Intent.SocialLoginClicked(it)) },
            onNavigateToTerms = { navigator.push(TermsScreen) },
            onNavigateToPrivacy = { navigator.push(PrivacyPolicyScreen) },
            onWithdrawnAccountRestore = {
                authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountRestoreConfirmed)
            },
            onWithdrawnAccountDismiss = {
                authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountDismissed)
            },
            onMessageShown = { authViewModel.sendIntent(AuthContract.Intent.MessageShown) },
        )
        LaunchedEffect(Unit) {
            authViewModel.effect.collect { effect ->
                when (effect) {
                    is AuthContract.Effect.NavigateToHome -> navigator.replaceAll(HomeScreen())

                    // 가입 직후에는 홈이 아니라 가입 로딩 → 페이월 순서로 보낸다.
                    is AuthContract.Effect.NavigateToSignUpLoading ->
                        navigator.replaceAll(SignUpLoadingScreen)

                    else -> Unit
                }
            }
        }
    }
}

/**
 * 앱 시작 화면. 로그인 상태가 정해질 때까지 머문 뒤 홈이나 온보딩으로 보낸다.
 *
 * 예전에는 MainActivity 가 무조건 온보딩을 시작 화면으로 띄우고, 인증 파이프라인이 늦게
 * LoggedIn 을 흘리면 그제서야 홈으로 바꿨다. 그래서 이미 로그인한 사용자도 온보딩이
 * 한 번 번쩍이고 지나갔다.
 */
@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
object SplashScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState by authViewModel.state.collectAsState()

        var retryToken by remember { mutableIntStateOf(0) }

        SplashContent()
        LaunchedEffect(authState.isLoading, authState.isAuthenticated, retryToken) {
            delay(900.milliseconds)
            if (authState.isLoading) return@LaunchedEffect
            if (!authState.isAuthenticated) {
                navigator.replaceAll(OnboardingScreen)
                return@LaunchedEffect
            }
        }
    }
}
/**
 * 가입 직후 페이월로 넘어가기 전의 짧은 대기 화면.
 *
 * 화면 전환이 곧바로 두 번 일어나면 가입이 끝난 것을 알아채기 어려워서, 1.2초만 머물렀다가
 * 페이월로 넘긴다. 1회용 플래그는 여기서 소비하므로, 페이월에서 되돌아오거나 앱을 다시 켜도
 * 같은 흐름이 반복되지 않는다.
 */
@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
object SignUpLoadingScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val authViewModel = koinScreenModel<AuthViewModel>()

        LaunchedEffect(Unit) {
            delay(1200.milliseconds)
            authViewModel.consumeSignUpPending()
            navigator.replaceAll(PaywallScreen(fromSignUp = true))
        }
        SignUpLoadingContent()
    }
}

@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
data class HomeScreen(
    val initialTab: HomeTab? = null,
    val sessionId: String? = null
) : Screen {
    @Composable
    override fun Content() {

        val uriHandler = LocalUriHandler.current
        val navigator = LocalNavigator.currentOrThrow
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState by authViewModel.state.collectAsState()
        val premiumGate = koinInject<PremiumGate>()
        val isUserPremium by premiumGate.isPremium.collectAsState()
        val homeViewModel = koinScreenModel<HomeViewModel>()
        val alarmViewModel = koinScreenModel<AlarmViewModel>()
        val musicViewModel = koinScreenModel<MusicViewModel>()
        val trackingViewModel = koinScreenModel<TrackingViewModel>()
        val trackingState by trackingViewModel.state.collectAsState()
        val reportViewModel = koinScreenModel<ReportViewModel>()
        val homeState by homeViewModel.state.collectAsState()
        val musicState by musicViewModel.state.collectAsState()
        val chatViewModel = koinScreenModel<ChatViewModel>()
        val settingViewModel = koinScreenModel<SettingViewModel>()
        val progressViewModel = koinScreenModel<ProgressViewModel>()
        val progressState by progressViewModel.state.collectAsState()
        val isGuest = !authState.isAuthenticated || authState.userType is User.AuthInfo.Guest
        // "오늘의 추천" — ReportViewModel 은 init 에서 이미 최신 세션을 불러와 있으므로(싱글톤이라
        // 리포트 탭을 안 들어가도 채워져 있다) 별도 조회 없이 그 결과만 재사용해 판정→추천 트랙을 뽑는다.
        val homeReportState by reportViewModel.state.collectAsState()
        val recommendedMusic = remember(homeReportState.reportData, musicState.musicList) {
            val data = homeReportState.reportData
            if (data == null) {
                emptyList()
            } else {
                val findingCodes = SleepAdviceAnalyzer.analyze(data).map { it.code }
                MusicRecommendationRules.musicNamesFor(findingCodes)
                    .mapNotNull { name -> musicState.musicList.find { it.musicName == name } }
            }
        }
        // 홈 탭으로 돌아올 때마다 최신 별 상태를 다시 읽는다(새로 쌓인 측정 기록이 바로 반영되도록).
        LaunchedEffect(homeState.selectedTab) {
            if (homeState.selectedTab == HomeTab.HOME) progressViewModel.refresh()
        }
        // 프리미엄 + 자동 추천 설정 ON + 수동 선택 이력 없음일 때만 내부에서 적용한다(FR-2).
        // 추천 목록이 바뀌거나(판정 갱신·카탈로그 로드) 설정을 막 켰을 때(수동 선택 플래그가
        // 초기화된 직후) 다시 시도한다 — 토글만 켜고 끝나면 다음 추천 갱신까지 체감이 안 된다.
        LaunchedEffect(recommendedMusic, musicState.isAutoRecommendEnabled) {
            if (recommendedMusic.isNotEmpty()) {
                musicViewModel.applyRecommendationIfAllowed(recommendedMusic.map { it.musicName })
            }
        }

        val permissionViewModel = koinScreenModel<PermissionViewModel>()
        val permissionState by permissionViewModel.state.collectAsState()
        // 권한 요청 뒤 곧바로 측정으로 이어가기 위해 원래 의도를 기억해 둔다.
        var pendingMusicName by remember { mutableStateOf<String?>(null) }
        var hasPendingStart by remember { mutableStateOf(false) }
        // 배터리 최적화 제외 안내 팝업을 닫은 뒤에도 원래 하려던 측정으로 이어가기 위해 기억해 둔다.
        var pendingBatteryOptMusicName by remember { mutableStateOf<String?>(null) }
        var showBatteryOptimizationDialog by remember { mutableStateOf(false) }
        // 프로세스가 강제 종료되어 지난 측정이 중단된 채로 다시 열렸을 때 한 번 안내한다.
        var showInterruptedSessionDialog by remember { mutableStateOf(false) }

        /**
         * 배터리 최적화 안내 다이얼로그를 닫은 뒤(설정으로 이동이든, 그냥 닫기든) 원래
         * 하려던 측정 시작으로 이어간다. 배터리 최적화는 측정을 막는 권한이 아니므로, 설정으로
         * 가지 않고 닫아도 그대로 진행된다.
         */
        fun proceedAfterBatteryOptDialog() {
            trackingViewModel.sendIntent(
                TrackingContract.Intent.StartTracking(
                    trackingState.durationMillis,
                    pendingBatteryOptMusicName
                )
            )
        }

        val permissionProbe = rememberPermissionHandler { type, granted ->
            permissionViewModel.updatePermission(type, granted)
            // 거부했을 때 앱 배터리 설정 화면으로 보내는 건 플랫폼 레이어(batteryLauncher
            // 콜백)가 이미 처리했으므로, 여기서는 허용된 경우에만 이어서 진행한다.
            if (type == PermissionType.BATTERY_OPTIMIZATION && granted) {
                proceedAfterBatteryOptDialog()
            }
        }

        /** 수면 설정(알람) 화면으로 이동한다. */
        fun navigateToSleepSetting() {
            navigator.push(SleepSettingScreen)
        }

        /** 권한 확인/요청 뒤 실제 측정 시작으로 이어간다. */
        fun requestPermission(musicName: String?) {
            // 최신 권한 상태를 다시 읽어 ViewModel의 상태를 동기화한다(설정에서 권한을 바꿨을 수 있음).
            val current = permissionProbe.checkPermissionState()
            permissionViewModel.updatePermission(PermissionType.AUDIO, current.audio)
            permissionViewModel.updatePermission(PermissionType.NOTIFICATION, current.notification)
            permissionViewModel.updatePermission(
                PermissionType.BATTERY_OPTIMIZATION,
                current.batteryOptimizationIgnored
            )

            if (!current.isAllGranted()) {
                // 앱이 만든 안내 시트 대신 안드로이드 기본 권한 대화상자를 띄운다.
                // 결과는 위 rememberPermissionHandler 콜백으로 들어오고, 아래 LaunchedEffect 가
                // 전부 허용된 것을 보면 원래 하려던 측정으로 이어 간다.
                pendingMusicName = musicName
                hasPendingStart = true
                permissionProbe.requestTrackingPermissions()
                return
            }

            if (!current.batteryOptimizationIgnored) {
                // 측정을 막지는 않지만, 꺼져 있는 동안은 매번 왜 필요한지 안내한다.
                pendingBatteryOptMusicName = musicName
                showBatteryOptimizationDialog = true
                return
            }

            // 권한도 있고 배터리 최적화도 꺼져 있지 않으므로 바로 측정을 시작한다 — 실제
            // 센서/서비스 시작은 TrackingViewModel.sendIntent 내부에서
            // trackingManager.start(...)로 위임된다.
            trackingViewModel.sendIntent(
                TrackingContract.Intent.StartTracking(trackingState.durationMillis, musicName)
            )
        }
        // 이 화면이 리포트용 sessionId를 들고 다시 열렸을 때, 해당 탭을 자동으로 선택한다.
        //
        // 🐛 버그 수정: initialTab/sessionId는 이 HomeScreen 인스턴스가 back stack에 남아 있는
        // 동안 바뀌지 않는 생성자 값이다. 그런데 자식 화면(계정 설정 등)을 밀었다가 뒤로가기로
        // 돌아올 때마다 이 Content()가 통째로 다시 컴포지션되면서 LaunchedEffect가 매번 재실행돼,
        // 측정 종료 후 한 번 박힌 initialTab(예: REPORT)으로 사용자가 방금 고른 탭을 계속
        // 덮어썼다 — 마이페이지에서 메뉴에 들어갔다 나오면 리포트 탭으로 튕기던 원인이 이것이다.
        // rememberSaveable로 "이미 적용했는지"를 같은 화면 인스턴스 생애 동안 기억해 한 번만 적용한다.
        var initialTabApplied by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(initialTab, sessionId) {
            if (initialTab != null && !initialTabApplied) {
                homeViewModel.sendIntent(HomeContract.Intent.SelectBottomTab(initialTab))
                initialTabApplied = true
            }
        }
        // 리포트 탭이 선택될 때마다 보여줄 세션 데이터를 불러온다.
        LaunchedEffect(homeState.selectedTab, sessionId) {
            if (homeState.selectedTab == HomeTab.REPORT) {
                // 측정을 막 끝내고 넘어왔다면 그 세션을 ID로 직접 연다.
                // 최신 세션 추측에만 의존하면 저장 커밋이 늦을 때 미리보기가 떴다.
                if (sessionId != null) {
                    reportViewModel.loadSession(sessionId)
                } else {
                    reportViewModel.refreshToLatestSession()
                }
            }
        }
        LaunchedEffect(Unit) {
            homeViewModel.effect.collect { effect ->
                when (effect) {
                    is HomeContract.Effect.NavigateToSleepSetting -> navigator.push(
                        SleepSettingScreen
                    )
                    is HomeContract.Effect.NavigateToReport -> {
                        homeViewModel.sendIntent(HomeContract.Intent.SelectBottomTab(HomeTab.REPORT))
                    }
                    else -> {}
                }
            }
        }
        // TrackingViewModel이 측정 시작을 완료 처리하면(NavigateToTracking) 측정 화면으로 이동한다.
        // 이것이 홈→측정 화면 전환이 일어나는 실제 지점이다.
        LaunchedEffect(Unit) {
            trackingViewModel.effect.collect { effect ->
                when (effect) {
                    is TrackingContract.Effect.NavigateToTracking -> navigator.push(
                        TrackingScreen(
                            effect.durationMillis,
                            effect.sessionId
                        )
                    )
                    is TrackingContract.Effect.ShowInterruptedSessionNotice -> {
                        showInterruptedSessionDialog = true
                    }
                    else -> {}
                }
            }
        }
        LaunchedEffect(musicViewModel) {
            musicViewModel.effect.collect { effect ->
                when (effect) {
                    MusicContract.Effect.NavigateToPaywall -> navigator.push(PaywallScreen())
                }
            }
        }
        LaunchedEffect(Unit) {
            authViewModel.effect.collect { effect ->
                when (effect) {
                    is AuthContract.Effect.NavigateToHome -> navigator.replaceAll(HomeScreen())

                    // 가입 직후에는 홈이 아니라 가입 로딩 → 페이월 순서로 보낸다.
                    is AuthContract.Effect.NavigateToSignUpLoading ->
                        navigator.replaceAll(SignUpLoadingScreen)
                    else -> Unit
                }
            }
        }
        LaunchedEffect(settingViewModel) {
            settingViewModel.effect.collect { effect ->
                when (effect) {
                    SettingContract.Effect.NavigateToPaywall -> navigator.push(PaywallScreen())
                    SettingContract.Effect.NavigateToReview -> uriHandler.openUri("https://play.google.com/store/apps/details?id=com.soundsleeper.app")
                    SettingContract.Effect.NavigateToSubscriptionManage -> uriHandler.openUri("https://play.google.com/store/account/subscriptions?package=com.soundsleeper.app")
                    SettingContract.Effect.NavigateToStorePage -> uriHandler.openUri("https://play.google.com/store/apps/details?id=com.soundsleeper.app")
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(SleepTheme.background),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .weight(0.8f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
            ) {

                when (homeState.selectedTab) {
                    HomeTab.REPORT -> {
                        ReportContent(
                            trackingState = trackingViewModel.state.collectAsState().value,
                            reportState = reportViewModel.state.collectAsState().value,
                            isUserPremium = isUserPremium,
                            isGuest = isGuest,
                            onDateSelected = {
                                reportViewModel.sendIntent(ReportContract.Intent.SelectDate(it))
                            },
                            onToggleCalendarExpanded = {
                                reportViewModel.sendIntent(ReportContract.Intent.ToggleCalendar(it))
                            },
                            onPrevClicked = { unit ->
                                reportViewModel.sendIntent(ReportContract.Intent.PrevClicked(unit))
                            },
                            onNextClicked = { unit ->
                                reportViewModel.sendIntent(ReportContract.Intent.NextClicked(unit))
                            },
                            onReportDeleteClicked = { sessionId ->
                                reportViewModel.sendIntent(ReportContract.Intent.DeleteReport(sessionId))
                            },
                            onConfirmDelete = { sessionId ->
                                reportViewModel.sendIntent(ReportContract.Intent.ConfirmDelete(sessionId))
                            },
                            onDismissDeleteDialog = {
                                reportViewModel.sendIntent(ReportContract.Intent.DismissDeleteDialog)
                            },
                            onUpgradeClicked = { navigator.push(PaywallScreen()) },
                            // 조언은 세션이 정해진 뒤에 부른다. 프리미엄이 아니면
                            // ViewModel 쪽에서 호출 자체를 건너뛴다(LLM 비용).
                            onRequestAdvice = {
                                reportViewModel.loadSleepAdvice()
                            }
                        )
                    }


                    // 🎨 UI/UX 개편: "전체 카탈로그는 별도 음악 탭으로" — 홈은 추천 음악 +
                    // 현재 음악 카드만 보여주고, 2x2 그리드 전체 목록은 여기로 옮겼다.
                    // 콜백은 바로 아래 else-> HomeContent(...)가 쓰는 것과 동일하다.
                    // 🎨 UI/UX 개편: "현재 재생 카드 + 카테고리별 세로 목록" — 2열 그리드
                    // 대신, 탭 하나를 통째로 쓰는 화면이라 지금 곡을 맨 위에 고정하고
                    // 카테고리를 전부 펼쳐 쭉 훑어볼 수 있게 한다.
                    HomeTab.MUSIC -> MusicListContent(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        musicState = musicState,
                        elapsedSleepMusicSeconds = musicViewModel.elapsedSleepMusicSeconds.collectAsState().value,
                        isUserPremium = isUserPremium,
                        onTogglePlaying = { musicViewModel.sendIntent(MusicContract.Intent.TogglePlaying) },
                        onMusicSelected = { music ->
                            musicViewModel.sendIntent(MusicContract.Intent.MusicSelected(music))
                        },
                        onWaveOverlayToggled = { music ->
                            musicViewModel.sendIntent(MusicContract.Intent.WaveOverlayToggled(music))
                        },
                        onToggleFavorite = { music ->
                            musicViewModel.sendIntent(MusicContract.Intent.ToggleFavorite(music))
                        },
                        onLockedTrackClicked = { navigator.push(PaywallScreen()) },
                        onSendMusicIntent = { intent -> musicViewModel.sendIntent(intent) },
                    )

                    HomeTab.MYPAGE -> SettingContent(
                        authViewModel = authViewModel,
                        settingViewModel = settingViewModel,
                        progressState = progressState,
                        onSocialLogin = { authViewModel.sendIntent(AuthContract.Intent.SocialLoginClicked(it)) },
                        onNavigateToAccountSetting = { navigator.push(AccountSettingScreen) },
                        onNavigateToSleepSetting = { navigateToSleepSetting() },
                        onWithdrawnAccountRestore = {
                            authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountRestoreConfirmed)
                        },
                        onWithdrawnAccountDismiss = {
                            authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountDismissed)
                        },
                        onNavigateToAppInfo = { navigator.push(AppInfoScreen) },
                        onChatClick = { chatViewModel.openChat() },
                        onNavigateToTerms = { navigator.push(TermsScreen) },
                        onNavigateToPrivacy = { navigator.push(PrivacyPolicyScreen) },
                    )

                    else -> HomeContent(
                        alarmState = alarmViewModel.state.collectAsState().value,
                        musicState = musicState,
                        isUserPremium = isUserPremium,
                        progressState = progressState,
                        isGuest = isGuest,
                        recommendedMusic = recommendedMusic,
                        onLockedTrackClicked = { navigator.push(PaywallScreen()) },
                        onStartTracking = { musicName -> requestPermission(musicName) },
                        onMusicSelected = { music -> musicViewModel.sendIntent(MusicContract.Intent.MusicSelected(music)) },
                        onToggleFavorite = { music -> musicViewModel.sendIntent(MusicContract.Intent.ToggleFavorite(music)) },
                        onNavigateToSleepSetting = { navigateToSleepSetting() },
                        onProgressCardClicked = { navigator.push(AccountSettingScreen) },
                        onTogglePlaying = { musicViewModel.sendIntent(MusicContract.Intent.TogglePlaying) },
                        onSendMusicIntent = { intent -> musicViewModel.sendIntent(intent) },
                    )
                }
            }
            CustomBottomTabBar(
                homeState = homeState,
                onBottomTabSelected = { tab ->
                    homeViewModel.sendIntent(HomeContract.Intent.SelectBottomTab(tab))
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 시스템 권한 대화상자에서 전부 허용되면 원래 하려던 측정으로 이어 간다.
        // 사용자가 다시 "수면 시작"을 누르게 만들면 방금 한 동작이 헛수고처럼 느껴진다.
        LaunchedEffect(permissionState, hasPendingStart) {
            if (hasPendingStart && permissionState.isAllGranted()) {
                hasPendingStart = false
                requestPermission(pendingMusicName)
            }
        }

        if (showBatteryOptimizationDialog) {
            CustomDialog(
                onDismissRequest = {
                    showBatteryOptimizationDialog = false
                    proceedAfterBatteryOptDialog()
                },
                title = stringResource(Res.string.battery_optimization_dialog_title),
                message = stringResource(Res.string.battery_optimization_dialog_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.battery_optimization_dialog_confirm),
                    onClick = {
                        showBatteryOptimizationDialog = false
                        permissionProbe.request(PermissionType.BATTERY_OPTIMIZATION)
                    },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_close),
                    onClick = {
                        showBatteryOptimizationDialog = false
                        proceedAfterBatteryOptDialog()
                    },
                ),
            )
        }

        if (showInterruptedSessionDialog) {
            CustomDialog(
                onDismissRequest = { showInterruptedSessionDialog = false },
                title = stringResource(Res.string.tracking_interrupted_session_title),
                message = stringResource(Res.string.tracking_interrupted_session_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.common_confirm_short),
                    onClick = { showInterruptedSessionDialog = false },
                ),
            )
        }
    }
}
@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
data class TrackingScreen(
    val durationMillis: Long, val sessionId: String
) : Screen {
    /**
     * 측정 중(실시간 수면 분석) 화면. 수면 사이클의 핵심 화면으로,
     * [TrackingViewModel]의 상태를 구독해 실시간 수면 단계/경과 시간을 보여주고,
     * 트래킹이 끝나면(수동 종료 또는 알람) 아래 effect collector를 통해 기상/리포트/홈으로 이동한다.
     */
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val trackingViewModel = koinScreenModel<TrackingViewModel>()
        val trackingState by trackingViewModel.state.collectAsState()
        val alarmViewModel = koinScreenModel<AlarmViewModel>()
        val musicViewModel = koinScreenModel<MusicViewModel>()
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState by authViewModel.state.collectAsState()
        val premiumGate = koinInject<PremiumGate>()
        val isUserPremium by premiumGate.isPremium.collectAsState()

        val coroutineScope = rememberCoroutineScope()
        val pagerState = rememberPagerState(pageCount = { 2 })

        LaunchedEffect(musicViewModel) {
            musicViewModel.effect.collect { effect ->
                when (effect) {
                    MusicContract.Effect.NavigateToPaywall -> navigator.push(PaywallScreen())
                }
            }
        }
        // 측정 종료 후 어디로 이동할지는 TrackingViewModel이 결정해 effect로 흘려보낸다.
        LaunchedEffect(Unit) {
            trackingViewModel.effect.collect { effect ->
                when (effect) {
                    is TrackingContract.Effect.NavigateToWakeUp -> {
                        // 알람 시각이 되어 자동으로 깨운 경우 — 기상 화면으로 이동.
                        navigator.push(WakeUpScreen)
                    }
                    is TrackingContract.Effect.NavigateToReport -> {
                        // 측정이 정상적으로 끝나 분석 결과가 저장된 경우 —
                        // 홈 화면을 리포트 탭으로 바꿔 끼워 넣어(스택 교체) 결과를 보여준다.
                        navigator.replaceAll(
                            HomeScreen(
                                initialTab = HomeTab.REPORT,
                                sessionId = effect.sessionId
                            )
                        )
                    }
                    is TrackingContract.Effect.NavigateToHome -> {
                        navigator.replaceAll(HomeScreen()) // 기본 홈으로 복귀
                    }
                    else -> {}
                }
            }
        }
        // 예전에는 여기서도 isAlarmTriggered 를 보고 WakeUpScreen 을 한 번 더 push 했다.
        // isAlarmTriggered 는 측정 중 해제되지 않아서, 이 화면이 다시 구성될 때마다 같은
        // 화면이 스택에 중복으로 쌓였다. 진입 경로는 위의 NavigateToWakeUp 하나로 둔다.
        TrackingContent(
            trackingState = trackingState,
            alarmState = alarmViewModel.state.collectAsState().value,
            musicState = musicViewModel.state.collectAsState().value,
            pagerState = pagerState,
            onChangePage = { page ->
                coroutineScope.launch {
                    pagerState.scrollToPage(page)
                }
            },
            elapsedSleepMusicSeconds = musicViewModel.elapsedSleepMusicSeconds.collectAsState().value,
            elapsedSleepTimeMillis = trackingViewModel.elapsedSleepTimeMillis.collectAsState().value,
            onFinishTracking = { trackingViewModel.sendIntent(TrackingContract.Intent.FinishTracking) },
            onTogglePlaying = { musicViewModel.sendIntent(MusicContract.Intent.TogglePlaying) },
            onMusicSelected = { music -> musicViewModel.sendIntent(MusicContract.Intent.MusicSelected(music)) },
            onWaveOverlayToggled = { music -> musicViewModel.sendIntent(MusicContract.Intent.WaveOverlayToggled(music)) },
            onSendMusicIntent = { intent -> musicViewModel.sendIntent(intent) },
            onToggleFavorite = { music -> musicViewModel.sendIntent(MusicContract.Intent.ToggleFavorite(music)) },
            isUserPremium = isUserPremium,
            onLockedTrackClicked = { navigator.push(PaywallScreen()) },
            onChangeAlarmHour = { hour -> alarmViewModel.sendIntent(AlarmContract.Intent.ChangeAlarmHour(hour)) },
            onChangeAlarmMinute = { minute, index ->
                alarmViewModel.sendIntent(AlarmContract.Intent.ChangeAlarmMinute(minute, index))
            },
        )
    }
}

@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
object WakeUpScreen : Screen {
    /**
     * 알람이 울려 사용자를 깨우는 화면. "알람 끄기"를 누르면 [AlarmViewModel]이
     * 측정을 마무리하고 그 결과(리포트로 갈지 홈으로 갈지)를 effect로 알려준다.
     */
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val alarmViewModel = koinScreenModel<AlarmViewModel>()

        LaunchedEffect(Unit) {
            alarmViewModel.effect.collect { effect ->
                when (effect) {
                    is AlarmContract.Effect.NavigateToReport -> {
                        navigator.replaceAll(
                            HomeScreen(
                                initialTab = HomeTab.REPORT,
                                sessionId = effect.sessionId
                            )
                        )
                    }
                    // 측정이 30분 미만이면 리포트 대신 홈으로 간다. 이 분기가 없어서
                    // 짧게 잰 날에는 일어나기를 눌러도 기상 화면에 그대로 멈춰 있었다.
                    is AlarmContract.Effect.NavigateToHome -> {
                        navigator.replaceAll(HomeScreen())
                    }
                }
            }
        }
        WakeUpContent(
            onStopAlarm = { alarmViewModel.sendIntent(AlarmContract.Intent.StopAlarm) },
        )
    }
}
object SleepSettingScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val alarmViewModel = koinScreenModel<AlarmViewModel>()
        val permissionViewModel = koinScreenModel<PermissionViewModel>()
        val permissionState by permissionViewModel.state.collectAsState()
        val permissionProbe = rememberPermissionHandler { type, granted ->
            permissionViewModel.updatePermission(type, granted)
        }
        LaunchedEffect(Unit) {
            val current = permissionProbe.checkPermissionState()
            permissionViewModel.updatePermission(PermissionType.EXACT_ALARM, current.exactAlarmGranted)
            permissionViewModel.updatePermission(
                PermissionType.FULL_SCREEN_INTENT,
                current.fullScreenIntentGranted
            )
        }
        LaunchedEffect(Unit) {
            alarmViewModel.effect.collect { effect ->
                when (effect) {
                    is AlarmContract.Effect.NavigateToHome -> navigator.pop()
                    else -> {}
                }
            }
        }
        DisposableEffect(Unit) {
            onDispose {
                alarmViewModel.sendIntent(AlarmContract.Intent.StopAlarmPreview)
            }
        }

        SleepSettingContent(
            alarmState = alarmViewModel.state.collectAsState().value,
            onChangeAlarmHour = { alarmViewModel.sendIntent(AlarmContract.Intent.ChangeAlarmHour(it)) },
            onChangeAlarmMinute = { minute, index ->
                alarmViewModel.sendIntent(AlarmContract.Intent.ChangeAlarmMinute(minute, index))
            },
            onChangeReminderHour = { alarmViewModel.sendIntent(AlarmContract.Intent.ChangeReminderHour(it)) },
            onChangeReminderMinute = { minute, index ->
                alarmViewModel.sendIntent(AlarmContract.Intent.ChangeReminderMinute(minute, index))
            },
            onToggleAlarm = { alarmViewModel.sendIntent(AlarmContract.Intent.ToggleAlarm) },
            onSelectAlarmSound = {
                alarmViewModel.sendIntent(
                    AlarmContract.Intent.SelectAlarmSound(it)
                )
            },
            onChangeVolume = { alarmViewModel.sendIntent(AlarmContract.Intent.ChangeVolume(it)) },
            onToggleSmartAlarm = { alarmViewModel.sendIntent(AlarmContract.Intent.ToggleSmartAlarm) },
            onSelectSmartAlarmRange = {
                alarmViewModel.sendIntent(
                    AlarmContract.Intent.SelectSmartAlarmRange(it)
                )
            },
            onToggleSleepReminder = { alarmViewModel.sendIntent(AlarmContract.Intent.ToggleSleepReminder(it)) },
            onStopAlarmPreview = { alarmViewModel.sendIntent(AlarmContract.Intent.StopAlarmPreview) },
            onBackClick = { navigator.pop() },
            showWakeAlarmReliabilityHint = !permissionState.exactAlarmGranted ||
                !permissionState.fullScreenIntentGranted,
            onRequestWakeAlarmReliability = {
                if (!permissionState.exactAlarmGranted) {
                    permissionProbe.request(PermissionType.EXACT_ALARM)
                } else {
                    permissionProbe.request(PermissionType.FULL_SCREEN_INTENT)
                }
            },
        )
    }
}
@ExperimentalTime
@ExperimentalMaterial3Api
@ExperimentalCoroutinesApi
@ExperimentalSettingsApi
@InternalVoyagerApi
object AccountSettingScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState by authViewModel.state.collectAsState()
        // 리포트 탭과 같은 싱글톤 ReportViewModel을 재사용한다 — 계정 화면의 캘린더가
        // 리포트 탭의 달력과 같은 상태(선택한 날짜, 펼쳐진 달)를 공유한다.
        val reportViewModel = koinScreenModel<ReportViewModel>()
        val reportState by reportViewModel.state.collectAsState()
        LaunchedEffect(Unit) {
            authViewModel.effect.collect { effect ->
                when (effect) {
                    is AuthContract.Effect.NavigateToHome -> navigator.push(HomeScreen(initialTab = HomeTab.MYPAGE))
                    else -> Unit
                }
            }
        }
        // 연결된 로그인 수단은 로컬에 캐시하지 않는다. 들어올 때마다 서버에 물어야
        // 다른 기기에서 바뀐 연결 상태도 반영되고, 해제 가드와 판단이 어긋나지 않는다.
        LaunchedEffect(Unit) {
            authViewModel.sendIntent(AuthContract.Intent.AccountScreenShown)
        }
        AccountSettingContent(
            authState = authState,
            onLogoutClick = { authViewModel.sendIntent(AuthContract.Intent.LogoutClicked) },
            onWithdrawClick = { navigator.push(WithdrawalReasonScreen) },
            onSocialConnect = { authViewModel.sendIntent(AuthContract.Intent.SocialConnectClicked(it)) },
            onSocialDisConnect = { authViewModel.sendIntent(AuthContract.Intent.SocialDisConnectClicked(it)) },
            onLastAuthMethodBlockDismiss = {
                authViewModel.sendIntent(AuthContract.Intent.LastAuthMethodBlockDismissed)
            },
            onMessageShown = { authViewModel.sendIntent(AuthContract.Intent.MessageShown) },
            onResetDataClick = { authViewModel.sendIntent(AuthContract.Intent.ResetDataClicked) },
            onResetDataConfirmed = { authViewModel.sendIntent(AuthContract.Intent.ResetDataConfirmed) },
            onResetDataCancelled = { authViewModel.sendIntent(AuthContract.Intent.ResetDataCancelled) },
            onWithdrawnAccountRestore = {
                authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountRestoreConfirmed)
            },
            onWithdrawnAccountDismiss = {
                authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountDismissed)
            },
            reportState = reportState,
            onReportDateSelected = { reportViewModel.sendIntent(ReportContract.Intent.SelectDate(it)) },
            onReportPrevClicked = { reportViewModel.sendIntent(ReportContract.Intent.PrevClicked(it)) },
            onReportNextClicked = { reportViewModel.sendIntent(ReportContract.Intent.NextClicked(it)) },
        )
    }
}
/** 회원탈퇴 단계 1: 이유 선택 */
@ExperimentalTime
@ExperimentalMaterial3Api
@ExperimentalCoroutinesApi
@ExperimentalSettingsApi
@InternalVoyagerApi
object WithdrawalReasonScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState = authViewModel.state.collectAsState().value

        // 대안을 고르면 탈퇴 흐름에서 빠져나간다. 홈으로 돌아가는 경우는 흐름을 통째로
        // 벗어나는 것이므로 스택을 교체하고, 안내/약관처럼 읽고 돌아올 화면은 push 한다.
        // (1:1 문의는 카카오톡 채널 채팅을 띄우므로 네비게이션이 없다.)
        LaunchedEffect(Unit) {
            authViewModel.effect.collect { effect ->
                when (effect) {
                    is AuthContract.Effect.NavigateToHome ->
                        navigator.replaceAll(HomeScreen(initialTab = HomeTab.MYPAGE))
                    is AuthContract.Effect.NavigateToDataReset ->
                        navigator.push(AccountSettingScreen)

                    else -> Unit
                }
            }
        }

        WithdrawalReasonContent(
            authState = authState,
            onReasonSelected = { reason ->
                authViewModel.sendIntent(AuthContract.Intent.SelectWithdrawReason(reason))
                navigator.push(WithdrawalConfirmDetailScreen)
            },
            onAlternativeSelected = { alternative ->
                authViewModel.sendIntent(
                    when (alternative) {
                        WithdrawAlternative.TIP -> AuthContract.Intent.AlternativeTipClicked
                        WithdrawAlternative.GUIDE -> AuthContract.Intent.AlternativeGuideClicked
                        WithdrawAlternative.SUPPORT -> AuthContract.Intent.AlternativeSupportClicked
                        WithdrawAlternative.PRIVACY -> AuthContract.Intent.AlternativePrivacyClicked
                        // "기타"도 1:1 문의와 같은 카카오톡 채널로 보낸다.
                        WithdrawAlternative.OTHER -> AuthContract.Intent.AlternativeSupportClicked
                    }
                )
            },
            onBackClick = { navigator.pop() }
        )
    }
}

/** 회원탈퇴 단계 2: 안내 및 최종 확인 */
@ExperimentalTime
@ExperimentalMaterial3Api
@ExperimentalCoroutinesApi
@ExperimentalSettingsApi
@InternalVoyagerApi
object WithdrawalConfirmDetailScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState by authViewModel.state.collectAsState()

        LaunchedEffect(authState.withdrawStep) {
            // 탈퇴 완료 화면을 거치지 않고 바로 온보딩으로 보낸다 — 스택을 통째로
            // 교체해 뒤로가기로 돌아올 화면이 남지 않게 한다.
            if (authState.withdrawStep == WithdrawStep.DONE) {
                navigator.replaceAll(OnboardingScreen)
            }
        }

        WithdrawalConfirmDetailContent(
            authState = authState,
            onWithdrawClick = {
                authViewModel.sendIntent(AuthContract.Intent.WithdrawConfirmed)
            },
            onMessageShown = { authViewModel.sendIntent(AuthContract.Intent.MessageShown) },
            onBackClick = { navigator.pop() },
        )
    }
}
@OptIn(ExperimentalTime::class, ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class, ExperimentalSettingsApi::class,
    InternalVoyagerApi::class
)
data class PaywallScreen(val fromSignUp: Boolean = false) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val paywallViewModel = koinScreenModel<PaywallViewModel>()
        val state by paywallViewModel.state.collectAsState()

        val dismiss: () -> Unit = {
            if (fromSignUp) navigator.replaceAll(HomeScreen()) else navigator.pop()
        }

        LaunchedEffect(Unit) {
            paywallViewModel.sendIntent(PaywallContract.Intent.LoadPaywall)
        }
        LaunchedEffect(Unit) {
            paywallViewModel.effect.collect { effect ->
                when (effect) {
                    is PaywallContract.Effect.NavigateBack -> dismiss()
                    is PaywallContract.Effect.RequireLogin -> navigator.push(HomeScreen(initialTab = HomeTab.MYPAGE))
                    is PaywallContract.Effect.ShowToast -> Unit
                }
            }
        }
        PaywallContent(
            state = state,
            onSelectPlan = { paywallViewModel.sendIntent(PaywallContract.Intent.SelectPlan(it)) },
            onSubscribeClicked = { paywallViewModel.sendIntent(PaywallContract.Intent.SubscribeClicked) },
            onDismissError = { paywallViewModel.sendIntent(PaywallContract.Intent.DismissError) },
            onNavigateToTerms = { navigator.push(TermsScreen) },
            onNavigateToPrivacy = { navigator.push(PrivacyPolicyScreen) },
            onBackClick = dismiss,
        )
    }
}
object AppInfoScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val settingViewModel = koinScreenModel<SettingViewModel>()
        val settingState by settingViewModel.state.collectAsState()
        AppInfoContent(
            currentVersion = settingState.currentVersion,
            isLatestVersion = settingState.isLatestVersion,
            isCheckingVersion = settingState.isCheckingVersion,
            onOpenStorePage = {
                settingViewModel.sendIntent(SettingContract.Intent.OpenStorePage)
            },
            onBackClick = { navigator.pop() },
        )
    }
}
@ExperimentalTime
object TermsScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val viewModel = koinScreenModel<LegalViewModel> { parametersOf(LegalType.TERMS) }
        val state by viewModel.state.collectAsState()

        LegalContent(
            type = LegalType.TERMS,
            state = state,
            onRetry = viewModel::load,
            onBackClick = { navigator.pop() },
        )
    }
}

object PrivacyPolicyScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val viewModel = koinScreenModel<LegalViewModel> { parametersOf(LegalType.PRIVACY) }
        val state by viewModel.state.collectAsState()

        LegalContent(
            type = LegalType.PRIVACY,
            state = state,
            onRetry = viewModel::load,
            onBackClick = { navigator.pop() },
        )
    }
}
