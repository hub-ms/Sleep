@file:OptIn(ExperimentalStdlibApi::class)

package com.soundsleeper.app.ui.navigation
import com.soundsleeper.app.util.SleepAdviceAnalyzer
import com.soundsleeper.app.resources.permission_disclosure_continue
import com.soundsleeper.app.resources.permission_disclosure_mic_desc
import com.soundsleeper.app.resources.permission_disclosure_mic_title
import com.soundsleeper.app.resources.permission_disclosure_notification_desc
import com.soundsleeper.app.resources.permission_disclosure_notification_title
import com.soundsleeper.app.resources.common_later
import com.soundsleeper.app.ui.component.DialogInfoItem
import com.soundsleeper.app.resources.permission_disclosure_title
import com.soundsleeper.app.ui.component.SleepSnackbarHost
import com.soundsleeper.app.ui.component.showInfo
import com.soundsleeper.app.ui.onboarding.onboardingSurveyQuestions
import com.soundsleeper.app.ui.onboarding.OnboardingDiagnosisContent
import com.soundsleeper.app.ui.onboarding.OnboardingDiagnosis
import com.soundsleeper.app.enum_.MusicCategory
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import com.soundsleeper.app.platform.rememberPermissionHandler
import com.soundsleeper.app.enum_.PermissionType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.enum_.LegalType
import org.koin.compose.koinInject
import com.soundsleeper.app.AppConfig
import com.soundsleeper.app.platform.AnalyticsEvent
import com.soundsleeper.app.platform.AnalyticsTracker
import com.soundsleeper.app.ui.paywall.PaywallContract
import com.soundsleeper.app.ui.paywall.PaywallTrigger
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
import com.soundsleeper.app.ui.setting.SleepMeasurementGuideContent
import com.soundsleeper.app.ui.setting.ChatViewModel
import com.soundsleeper.app.ui.component.CustomDialog
import com.soundsleeper.app.ui.component.DialogAction
import com.soundsleeper.app.ui.component.DialogEmphasis
import com.soundsleeper.app.ui.component.MockDataBanner
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.common_confirm_short
import com.soundsleeper.app.resources.tracking_interrupted_session_title
import com.soundsleeper.app.resources.tracking_interrupted_session_message
import com.soundsleeper.app.resources.tracking_mic_permission_denied_title
import com.soundsleeper.app.resources.tracking_mic_permission_denied_message
import com.soundsleeper.app.resources.tracking_mic_permission_denied_action
import com.soundsleeper.app.resources.common_cancel
import com.soundsleeper.app.resources.guest_premium_login_confirm
import com.soundsleeper.app.resources.guest_premium_login_message
import com.soundsleeper.app.resources.guest_premium_login_title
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
import com.soundsleeper.app.ui.setting.SettingContract
import com.soundsleeper.app.ui.setting.SettingViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.core.parameter.parametersOf
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime

/** 첫 실행 온보딩(소개 + 로그인/게스트 시작) 화면. */
@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
object OnboardingScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val analytics = koinInject<AnalyticsTracker>()
        // 가치 제안만 담당한다. 로그인은 설문·진단 결과를 거친 뒤 SignUpScreen 이 맡는다.
        OnboardingContent(
            onStartSurvey = { navigator.push(OnboardingSurveyScreen) },
            // 설문까지 함께 건너뛴다 — 설문 화면에는 더 이상 자체 건너뛰기가 없다.
            onSkip = {
                analytics.track(AnalyticsEvent.OnboardingComplete(skipped = true))
                navigator.push(SignUpScreen)
            }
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
        val analytics = koinInject<AnalyticsTracker>()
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
                // 설문 답은 홈 음악 추천(MusicRecommendationRules.personalized)과 데모 리포트에서 읽어 쓴다.
                analytics.track(AnalyticsEvent.OnboardingComplete(skipped = false))
                // 마지막 설문 버튼("내 수면 리포트 보러 가기") → 답을 바탕으로 한 맞춤 진단 결과.
                navigator.push(OnboardingDiagnosisScreen)
            },
            // 설문 중간에 들어온 사용자도 가치 제안 화면으로 돌아가지 않고 바로 건너뛸 수
            // 있게 한다 — 가치 제안 화면의 건너뛰기(위 OnboardingScreen)와 같은 목적지.
            onSkip = {
                analytics.track(AnalyticsEvent.OnboardingComplete(skipped = true))
                navigator.push(SignUpScreen)
            }
        )
    }
}

/**
 * 온보딩 설문 직후의 맞춤 진단 결과. 답은 설문 화면이 방금 저장한 값을 읽는다
 * (화면에 답을 직접 들고 다니면 프로세스 복원 때 Voyager 가 직렬화해야 해서).
 */
@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
object OnboardingDiagnosisScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val settings = koinInject<ObservableSettings>()
        val diagnosis = remember { readSurveyDiagnosis(settings) }
        OnboardingDiagnosisContent(
            diagnosis = diagnosis,
            onStart = { navigator.push(SignUpScreen) },
        )
    }
}

/** 저장된 온보딩 설문 답으로 진단 결과를 만든다(진단 화면과 홈 추천이 같은 결과를 쓴다). */
private fun readSurveyDiagnosis(settings: ObservableSettings): OnboardingDiagnosis {
    val answers = onboardingSurveyQuestions.associate { question ->
        question.key to settings
            .getStringOrNull(PreferencesKeys.Onboarding.surveyAnswerKey(question.key))
            .orEmpty()
            .split(',')
            .filter { it.isNotBlank() }
            .toSet()
    }
    return OnboardingDiagnosis.from(answers)
}

/** 저장된 온보딩 설문 답 key 전부(고민·목표·바라는 변화). 추천 규칙에 넘긴다. */
private fun readSurveyAnswerKeys(settings: ObservableSettings): Set<String> =
    onboardingSurveyQuestions.flatMap { question ->
        settings.getStringOrNull(PreferencesKeys.Onboarding.surveyAnswerKey(question.key))
            .orEmpty()
            .split(',')
            .filter { it.isNotBlank() }
    }.toSet()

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
        val appConfig = koinInject<AppConfig>()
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

        SplashContent()

        // 🐛 버그 수정: 고정 900ms 타임아웃으로 "로그인 상태가 정해졌는지"를 추측했었다. 세션
        // 복원(observeAuthStatus 파이프라인)이 900ms보다 오래 걸리면(실측 2~13초, 기기/백엔드
        // 상태에 따라 들쭉날쭉) 이 화면이 먼저 온보딩으로 가 버리고, 뒤늦게 결정된 LoggedIn은
        // isAuthenticated=true를 조용히 state에만 남긴다. 그 상태가 바로 이 ViewModel(Koin
        // 싱글톤)에 영구히 남아, 이후 사용자가 수동으로 다시 로그인해도 "전환" 가드
        // (wasAuthenticated)가 이미 true라고 착각해 NavigateToHome을 영영 안 올린다 — 로그인은
        // 서버까지 성공하는데 화면만 로그인 화면에 멈추는 버그의 근본 원인이었다.
        //
        // 타임아웃 대신 파이프라인이 실제로 한 번이라도 흘렀다는 신호(hasResolvedInitialAuthStatus)를
        // 기다리고, 그사이/그 이후에 오는 NavigateToHome·NavigateToSignUpLoading effect도 이 화면이
        // 직접 collect해서 놓치지 않는다.
        LaunchedEffect(Unit) {
            authViewModel.effect.collect { effect ->
                when (effect) {
                    is AuthContract.Effect.NavigateToHome -> navigator.replaceAll(HomeScreen())
                    is AuthContract.Effect.NavigateToSignUpLoading -> navigator.replaceAll(SignUpLoadingScreen)
                    else -> Unit
                }
            }
        }
        LaunchedEffect(authState.hasResolvedInitialAuthStatus, authState.isAuthenticated) {
            if (!authState.hasResolvedInitialAuthStatus) return@LaunchedEffect
            if (!authState.isAuthenticated) {
                navigator.replaceAll(OnboardingScreen)
                return@LaunchedEffect
            }
            navigator.replaceAll(HomeScreen())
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

        val authState by authViewModel.state.collectAsState()
        // 처음 가입한 사람에게만 오는 화면(가입 축하). "시작하기"를 누르면 페이월로 간다.
        SignUpLoadingContent(
            nickname = authState.user?.nickname,
            onStart = {
                authViewModel.consumeSignUpPending()
                navigator.replaceAll(PaywallScreen(fromSignUp = true, trigger = PaywallTrigger.SIGN_UP))
            },
        )
    }
}

/** 하단 탭(홈·음악·리포트·마이)을 담는 메인 화면. 측정 시작 흐름(권한 → 가이드 → 측정)과 위젯 빠른 시작도 여기서 처리한다. */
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
        val settings = koinInject<ObservableSettings>()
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
        val isGuest = !authState.isAuthenticated || authState.userType is User.AuthInfo.Guest
        // 잠긴 음원을 눌렀을 때: 게스트도 회원과 똑같이 페이월로 보낸다. 로그인은 페이월에서
        // 실제로 결제 버튼을 누를 때만 요구한다(PaywallContract.Effect.RequireLogin).
        val onLockedTrackClicked: () -> Unit = {
            navigator.push(PaywallScreen(trigger = PaywallTrigger.LOCKED_MUSIC))
        }
        // 수면 빚 카드는 ReportViewModel(싱글톤, init 에서 최신 세션을 불러 둔다)의 결과를 쓴다.
        val homeReportState by reportViewModel.state.collectAsState()
        // "오늘의 추천" — 온보딩 "설문으로 본 나의 수면" 화면에서 보여 준 추천 음원을 그대로 쓴다.
        // 설문을 건너뛰었으면 기본 추천을 보여 준다.
        // 측정 기록이 생기면 최근 밤의 판정(잠들기 오래 걸림 등)과 설문 답을 함께 반영한다.
        // 예전에는 판정 자리에 빈 목록을 넘겨, 기록이 쌓여도 추천이 설문 결과 그대로였다.
        val latestRealReport = homeReportState.reportData?.takeIf { !homeReportState.isPreview }
        val surveyMusicNames = remember(latestRealReport?.sessionId) {
            val findings = latestRealReport
                ?.let { data -> SleepAdviceAnalyzer.analyze(data).map { it.code } }
                .orEmpty()
            if (findings.isEmpty()) {
                readSurveyDiagnosis(settings).recommendedMusic.ifEmpty {
                    MusicRecommendationRules.personalized(
                        emptyList(), emptyList(), limit = OnboardingDiagnosis.MAX_RECOMMENDED_MUSIC,
                    )
                }
            } else {
                MusicRecommendationRules.personalized(
                    findings, readSurveyAnswerKeys(settings), limit = OnboardingDiagnosis.MAX_RECOMMENDED_MUSIC,
                )
            }
        }
        val recommendedMusic = remember(surveyMusicNames, musicState.musicList) {
            surveyMusicNames
                .mapNotNull { name -> musicState.musicList.find { it.musicName == name } }
                // 뇌파는 메인 트랙이 아니라 겹쳐 트는 레이어라 추천 카드에 올리지 않는다.
                .filter { it.category != MusicCategory.WAVE }
        }
        val permissionViewModel = koinScreenModel<PermissionViewModel>()
        val permissionState by permissionViewModel.state.collectAsState()
        // 권한 요청 뒤 곧바로 측정으로 이어가기 위해 원래 의도를 기억해 둔다.
        var pendingMusicName by remember { mutableStateOf<String?>(null) }
        var hasPendingStart by remember { mutableStateOf(false) }
        // 프로세스가 강제 종료되어 지난 측정이 중단된 채로 다시 열렸을 때 한 번 안내한다.
        var showInterruptedSessionDialog by remember { mutableStateOf(false) }
        // 측정을 시작하려 했지만 마이크 권한이 없어 거부됐을 때 띄우는 안내.
        var showMicPermissionDialog by remember { mutableStateOf(false) }
        // 마이크 권한 사전 고지(Play 정책: 민감 권한은 시스템 팝업 전에 앱이 쓰임새를 먼저 알려야 한다).
        var showPermissionDisclosure by remember { mutableStateOf(false) }
        /**
         * 권한/배터리 최적화 확인이 끝나 실제로 측정을 시작해도 되는 지점에서 호출한다.
         * 첫 측정이라 수면 측정 가이드를 아직 보여준 적이 없으면, 바로 측정을 시작하는 대신
         * 가이드 화면으로 보낸다 — 그 화면의 확인 버튼이 플래그를 저장하고 측정을 시작한다.
         */
        fun beginTracking(musicName: String?, batteryOptimizationIgnored: Boolean = true) {
            val guideAlreadySeen = settings.getBoolean(PreferencesKeys.App.MEASUREMENT_GUIDE_SEEN, false)
            // 배터리 최적화 안내는 별도 대화상자가 아니라 가이드의 한 문항이다. 첫 측정이 아니어도
            // 아직 제외되지 않았으면 가이드를 다시 보여 준다(배터리 문항에서 바로 설정으로 갈 수 있다).
            if (!guideAlreadySeen || !batteryOptimizationIgnored) {
                navigator.push(
                    SleepMeasurementGuideScreen(startsTrackingOnConfirm = true, musicName = musicName)
                )
                return
            }
            trackingViewModel.sendIntent(
                TrackingContract.Intent.StartTracking(trackingState.durationMillis, musicName)
            )
        }

        val permissionProbe = rememberPermissionHandler { type, granted ->
            permissionViewModel.updatePermission(type, granted)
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
                pendingMusicName = musicName
                // 마이크가 아직 없으면 시스템 팝업 전에 왜 쓰는지(소리 크기·호흡 분석, 녹음 파일 저장 안 함)를
                // 먼저 알린다. 예전에는 시스템 팝업만 바로 띄워서 심사에서 "사전 고지 없음"으로 걸릴 수 있었다.
                if (!current.audio) {
                    showPermissionDisclosure = true
                    return
                }
                // 결과는 위 rememberPermissionHandler 콜백으로 들어오고, 아래 LaunchedEffect 가
                // 전부 허용된 것을 보면 원래 하려던 측정으로 이어 간다.
                hasPendingStart = true
                permissionProbe.requestTrackingPermissions()
                return
            }

            // 권한이 모두 있으면 측정으로 간다. 첫 측정이거나 배터리 최적화가 아직 켜져 있으면
            // beginTracking 이 수면 측정 가이드(배터리 문항 포함)를 먼저 보여 준다.
            beginTracking(musicName, batteryOptimizationIgnored = current.batteryOptimizationIgnored)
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
                    is TrackingContract.Effect.NavigateToPermissionGuide -> {
                        showMicPermissionDialog = true
                    }
                    else -> {}
                }
            }
        }
        LaunchedEffect(musicViewModel) {
            musicViewModel.effect.collect { effect ->
                when (effect) {
                    MusicContract.Effect.NavigateToPaywall ->
                        navigator.push(PaywallScreen(trigger = PaywallTrigger.LOCKED_MUSIC))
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
                    SettingContract.Effect.NavigateToPaywall -> navigator.push(PaywallScreen(trigger = PaywallTrigger.MY_PAGE))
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
            if (trackingState.isMockData) {
                MockDataBanner(modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top)))
            }
            Box(
                modifier = Modifier
                    .weight(0.8f)
                    .fillMaxWidth()
                    .let {
                        // 배너가 상태표시줄 인셋을 이미 먹었으면 여기서 또 먹지 않는다(이중 패딩 방지).
                        if (trackingState.isMockData) it
                        else it.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                    }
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
                            onUpgradeClicked = { navigator.push(PaywallScreen(trigger = PaywallTrigger.REPORT_UPGRADE)) },
                            // 조언은 세션이 정해진 뒤에 만든다. 프리미엄이 아니면 ViewModel 이 건너뛴다.
                            onRequestAdvice = {
                                reportViewModel.loadSleepAdvice()
                            },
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
                        onToggleFavorite = { music ->
                            musicViewModel.sendIntent(MusicContract.Intent.ToggleFavorite(music))
                        },
                        onLockedTrackClicked = onLockedTrackClicked,
                        onSendMusicIntent = { intent -> musicViewModel.sendIntent(intent) },
                    )

                    HomeTab.MYPAGE -> SettingContent(
                        authViewModel = authViewModel,
                        settingViewModel = settingViewModel,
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
                        isGuest = isGuest,
                        recommendedMusic = recommendedMusic,
                        elapsedSleepMusicSeconds = musicViewModel.elapsedSleepMusicSeconds.collectAsState().value,
                        onLockedTrackClicked = onLockedTrackClicked,
                        onStartTracking = { musicName -> requestPermission(musicName) },
                        onMusicSelected = { music -> musicViewModel.sendIntent(MusicContract.Intent.MusicSelected(music)) },
                        onToggleFavorite = { music -> musicViewModel.sendIntent(MusicContract.Intent.ToggleFavorite(music)) },
                        onNavigateToSleepSetting = { navigateToSleepSetting() },
                        onTogglePlaying = { musicViewModel.sendIntent(MusicContract.Intent.TogglePlaying) },
                        onSendMusicIntent = { intent -> musicViewModel.sendIntent(intent) },
                        sleepDebt = homeReportState.sleepDebt,
                        onSetBedtimeReminder = { time ->
                            alarmViewModel.sendIntent(AlarmContract.Intent.SetBedtimeReminder(time.hour, time.minute))
                        },
                        nickname = authState.user?.nickname,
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

        if (showPermissionDisclosure) {
            CustomDialog(
                onDismissRequest = { showPermissionDisclosure = false },
                title = stringResource(Res.string.permission_disclosure_title),
                confirm = DialogAction(
                    text = stringResource(Res.string.permission_disclosure_continue),
                    emphasis = DialogEmphasis.Filled,
                    onClick = {
                        showPermissionDisclosure = false
                        hasPendingStart = true
                        permissionProbe.requestTrackingPermissions()
                    },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_later),
                    onClick = { showPermissionDisclosure = false },
                ),
            ) {
                DialogInfoItem(
                    title = stringResource(Res.string.permission_disclosure_mic_title),
                    description = stringResource(Res.string.permission_disclosure_mic_desc),
                )
                DialogInfoItem(
                    title = stringResource(Res.string.permission_disclosure_notification_title),
                    description = stringResource(Res.string.permission_disclosure_notification_desc),
                )
            }
        }
        if (showMicPermissionDialog) {
            CustomDialog(
                onDismissRequest = { showMicPermissionDialog = false },
                title = stringResource(Res.string.tracking_mic_permission_denied_title),
                message = stringResource(Res.string.tracking_mic_permission_denied_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.tracking_mic_permission_denied_action),
                    onClick = {
                        showMicPermissionDialog = false
                        permissionProbe.request(PermissionType.AUDIO)
                    },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_cancel),
                    onClick = { showMicPermissionDialog = false },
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
/** 수면 측정 중 화면(경과 시간, 음악, 알람). 측정이 끝나면 기상 화면이나 리포트로 간다. */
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
                    MusicContract.Effect.NavigateToPaywall -> navigator.push(PaywallScreen(trigger = PaywallTrigger.LOCKED_MUSIC))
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
            onSendMusicIntent = { intent -> musicViewModel.sendIntent(intent) },
            onToggleFavorite = { music -> musicViewModel.sendIntent(MusicContract.Intent.ToggleFavorite(music)) },
            isUserPremium = isUserPremium,
            onLockedTrackClicked = { navigator.push(PaywallScreen(trigger = PaywallTrigger.LOCKED_MUSIC)) },
            onSetAlarmTime = { hour, minute, enable ->
                alarmViewModel.sendIntent(AlarmContract.Intent.SetAlarmTime(hour, minute, enable))
            },
            onDisableAlarm = {
                if (alarmViewModel.state.value.isAlarmEnabled) {
                    alarmViewModel.sendIntent(AlarmContract.Intent.ToggleAlarm)
                }
            },
        )
    }
}

/** 기상 알람이 울릴 때의 화면(알람 끄기). */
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
                    else -> {}
                }
            }
        }
        WakeUpContent(
            onStopAlarm = { alarmViewModel.sendIntent(AlarmContract.Intent.StopAlarm) },
        )
    }
}
/** 알람·취침 알림 설정 화면. */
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
                    // 무료 사용자가 잠긴 스마트 알람을 눌렀다.
                    is AlarmContract.Effect.NavigateToPaywall -> navigator.push(PaywallScreen(trigger = PaywallTrigger.LOCKED_MUSIC))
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
/** 계정 설정 화면(닉네임, 로그인 수단, 데이터 초기화, 로그아웃·탈퇴). */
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
        // 리포트 탭과 같은 싱글톤 ReportViewModel — 데이터 초기화가 끝나면 리포트를 새로 읽게 한다.
        val reportViewModel = koinScreenModel<ReportViewModel>()
        LaunchedEffect(Unit) {
            authViewModel.effect.collect { effect ->
                when (effect) {
                    is AuthContract.Effect.NavigateToHome -> navigator.push(HomeScreen(initialTab = HomeTab.MYPAGE))
                    is AuthContract.Effect.DataResetCompleted -> reportViewModel.refreshToLatestSession()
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
            onResetDataErrorDismissed = { authViewModel.sendIntent(AuthContract.Intent.ResetDataErrorDismissed) },
            onWithdrawnAccountRestore = {
                authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountRestoreConfirmed)
            },
            onWithdrawnAccountDismiss = {
                authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountDismissed)
            },
            onNicknameSave = { authViewModel.sendIntent(AuthContract.Intent.UpdateNickname(it)) },
            onNicknameErrorCleared = { authViewModel.sendIntent(AuthContract.Intent.NicknameErrorCleared) },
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
                    // 수면 측정 가이드 — 읽기 전용으로 보여준다(확인 버튼 없이 뒤로가기만).
                    is AuthContract.Effect.NavigateToSleepGuide ->
                        navigator.push(SleepMeasurementGuideScreen())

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

/**
 * 수면 측정 가이드 안내 화면.
 *
 * 두 경로에서 들어온다: (1) 첫 수면 측정에서 권한을 모두 허용한 직후
 * (`musicName`이 있으면 확인 버튼이 바로 측정을 시작한다 — [HomeScreen.Content]의
 * 권한 완료 지점 참고), (2) 회원탈퇴 사유 화면에서 "수면 측정 가이드 보러 가기"를
 * 눌렀을 때(읽기 전용, `musicName`이 null이라 확인 버튼 없이 뒤로가기만 보여준다).
 *
 * 측정 시작 직후 [TrackingContract.Effect.NavigateToTracking]을 이 화면 스스로 수집해
 * [TrackingScreen]으로 전환한다 — HomeScreen의 effect collector에 기대면, 이 화면이 그
 * collector 위에 떠 있는 동안 HomeScreen의 LaunchedEffect가 멈춰 있어 effect를 놓친다.
 */
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalSettingsApi
@InternalVoyagerApi
data class SleepMeasurementGuideScreen(
    // true면 이 화면이 측정 시작 그 자체를 담당한다(첫 측정 권한 허용 직후). false면
    // 읽기 전용 안내로만 쓴다(회원탈퇴 사유 화면의 "가이드 보러 가기").
    private val startsTrackingOnConfirm: Boolean = false,
    private val musicName: String? = null,
) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val trackingViewModel = koinScreenModel<TrackingViewModel>()
        val trackingState by trackingViewModel.state.collectAsState()
        val settings = koinInject<ObservableSettings>()
        // 배터리 최적화 문항: 설정에서 허용하고 돌아오면 결과 콜백으로 체크된다.
        var batteryOptimizationIgnored by remember { mutableStateOf(false) }
        val permissionHandler = rememberPermissionHandler { type, granted ->
            if (type == PermissionType.BATTERY_OPTIMIZATION) batteryOptimizationIgnored = granted
        }
        LaunchedEffect(Unit) {
            batteryOptimizationIgnored = permissionHandler.checkPermissionState().batteryOptimizationIgnored
        }

        LaunchedEffect(Unit) {
            trackingViewModel.effect.collect { effect ->
                when (effect) {
                    is TrackingContract.Effect.NavigateToTracking -> navigator.replace(
                        TrackingScreen(effect.durationMillis, effect.sessionId)
                    )
                    else -> Unit
                }
            }
        }

        SleepMeasurementGuideContent(
            onBackClick = { navigator.pop() },
            showStartButton = startsTrackingOnConfirm,
            isBatteryOptimizationIgnored = batteryOptimizationIgnored,
            onOpenBatterySettings = { permissionHandler.request(PermissionType.BATTERY_OPTIMIZATION) },
            onConfirm = {
                settings.putBoolean(PreferencesKeys.App.MEASUREMENT_GUIDE_SEEN, true)
                trackingViewModel.sendIntent(
                    TrackingContract.Intent.StartTracking(trackingState.durationMillis, musicName)
                )
            },
        )
    }
}
@OptIn(ExperimentalTime::class, ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class, ExperimentalSettingsApi::class,
    InternalVoyagerApi::class
)
/**
 * 구독 화면. [fromSignUp]이면 가입 직후 띄운 것이라 닫으면 홈으로 간다.
 * [trigger]는 어느 지점에서 띄웠는지로, `paywall_view` 분석 이벤트에 남는다.
 */
data class PaywallScreen(
    val fromSignUp: Boolean = false,
    val trigger: PaywallTrigger = PaywallTrigger.OTHER,
) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val paywallViewModel = koinScreenModel<PaywallViewModel>()
        val state by paywallViewModel.state.collectAsState()
        // 구독 시작·결제 대기·복원 결과 안내. 예전엔 ShowToast 를 버려서 "복원할 구매 없음"에도 반응이 없었다.
        val snackbarHostState = remember { SnackbarHostState() }

        val dismiss: () -> Unit = {
            if (fromSignUp) navigator.replaceAll(HomeScreen()) else navigator.pop()
        }
        // 비회원이 "구독 시작하기"를 눌렀을 때만 띄운다. 페이월 구경·플랜 선택까지는 로그인 없이 된다.
        var showLoginRequired by remember { mutableStateOf(false) }
        // 마이페이지 탭(카카오·구글 로그인 버튼)으로 보낸다. 새 HomeScreen 을 쌓지 않도록 기존 홈까지
        // 되돌린 뒤 그 자리를 마이페이지 탭으로 연 홈으로 바꾼다.
        val goToLogin: () -> Unit = {
            val loginHome = HomeScreen(initialTab = HomeTab.MYPAGE)
            if (navigator.items.any { it is HomeScreen }) {
                navigator.popUntil { it is HomeScreen }
                navigator.replace(loginHome)
            } else {
                navigator.replaceAll(loginHome)
            }
        }

        LaunchedEffect(Unit) {
            paywallViewModel.sendIntent(PaywallContract.Intent.Viewed(trigger))
            paywallViewModel.sendIntent(PaywallContract.Intent.LoadPaywall)
        }
        LaunchedEffect(Unit) {
            paywallViewModel.effect.collect { effect ->
                when (effect) {
                    is PaywallContract.Effect.NavigateBack -> dismiss()
                    is PaywallContract.Effect.RequireLogin -> showLoginRequired = true
                    is PaywallContract.Effect.ShowToast -> launch { snackbarHostState.showInfo(effect.message) }
                }
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            PaywallContent(
                state = state,
                onSelectPlan = { paywallViewModel.sendIntent(PaywallContract.Intent.SelectPlan(it)) },
                onSubscribeClicked = { paywallViewModel.sendIntent(PaywallContract.Intent.SubscribeClicked) },
                onDismissError = { paywallViewModel.sendIntent(PaywallContract.Intent.DismissError) },
                onNavigateToTerms = { navigator.push(TermsScreen) },
                onNavigateToPrivacy = { navigator.push(PrivacyPolicyScreen) },
                onBackClick = dismiss,
                onRestoreClicked = { paywallViewModel.sendIntent(PaywallContract.Intent.RestoreClicked) },
            )
            // 결제 실패 같은 에러는 화면 안 경고 상자(errorMessage)로 보이고, 여기는 구독·복원 결과 같은 안내만 온다.
            SleepSnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
            )
        }
        if (showLoginRequired) {
            CustomDialog(
                onDismissRequest = { showLoginRequired = false },
                title = stringResource(Res.string.guest_premium_login_title),
                message = stringResource(Res.string.guest_premium_login_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.guest_premium_login_confirm),
                    emphasis = DialogEmphasis.Filled,
                    onClick = {
                        showLoginRequired = false
                        goToLogin()
                    },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_cancel),
                    onClick = { showLoginRequired = false },
                ),
            )
        }
    }
}
/** 앱 정보 화면(오픈소스 라이선스). 버전 정보는 마이페이지 행에서 보여준다. */
object AppInfoScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        AppInfoContent(onBackClick = { navigator.pop() })
    }
}
/** 이용약관 화면. */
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

/** 개인정보처리방침 화면. */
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
