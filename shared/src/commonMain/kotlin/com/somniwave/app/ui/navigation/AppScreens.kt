@file:OptIn(ExperimentalStdlibApi::class)

package com.somniwave.app.ui.navigation
import kotlinx.datetime.toInstant
import com.somniwave.app.platform.OnAppResumed
import com.somniwave.app.util.SleepSessionUtil.sleepScore
import com.somniwave.app.util.SleepSessionUtil.longestPerDay
import cafe.adriel.voyager.navigator.Navigator
import com.somniwave.app.ui.component.WithdrawnAccountDialog
import com.somniwave.app.ui.component.AuthMethod
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.platform.rememberStoreLauncher
import androidx.compose.material3.rememberModalBottomSheetState
import com.somniwave.app.ui.component.showError
import com.somniwave.app.ui.component.SleepBottomSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.somniwave.app.ui.component.LoginButton
import com.somniwave.app.ui.theme.title
import com.somniwave.app.ui.theme.body
import com.somniwave.app.util.SleepAdviceAnalyzer
import com.somniwave.app.resources.permission_disclosure_continue
import com.somniwave.app.resources.permission_disclosure_mic_desc
import com.somniwave.app.resources.permission_disclosure_mic_title
import com.somniwave.app.resources.permission_disclosure_notification_desc
import com.somniwave.app.resources.permission_disclosure_notification_title
import com.somniwave.app.resources.common_later
import com.somniwave.app.ui.component.DialogInfoItem
import com.somniwave.app.resources.permission_disclosure_title
import com.somniwave.app.resources.ic_mic
import com.somniwave.app.resources.ic_alarm
import com.somniwave.app.ui.component.SleepSnackbarHost
import com.somniwave.app.ui.component.showInfo
import com.somniwave.app.ui.onboarding.onboardingSurveyQuestions
import com.somniwave.app.ui.onboarding.OnboardingDiagnosisContent
import com.somniwave.app.ui.onboarding.OnboardingDiagnosis
import com.somniwave.app.enum_.MusicCategory
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.first
import com.somniwave.app.platform.rememberPermissionHandler
import com.somniwave.app.enum_.PermissionType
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.somniwave.app.ui.tracking.WakeUpContent
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.russhwolf.settings.ExperimentalSettingsApi
import com.somniwave.app.ui.setting.AccountSettingContent
import com.somniwave.app.ui.setting.LoginBenefitsContent
import com.somniwave.app.ui.setting.SettingContent
import com.somniwave.app.ui.alarm.AlarmContract
import com.somniwave.app.ui.alarm.AlarmViewModel
import com.somniwave.app.ui.auth.AuthContract
import com.somniwave.app.ui.auth.AuthViewModel
import com.somniwave.app.ui.auth.SignUpLoadingContent
import com.somniwave.app.ui.auth.WithdrawStep
import com.somniwave.app.ui.home.HomeContent
import com.somniwave.app.ui.home.HomeContract
import com.somniwave.app.ui.home.HomeViewModel
import com.somniwave.app.ui.home.HomeTab
import com.somniwave.app.ui.home.MusicListContent
import com.somniwave.app.ui.music.MusicContract
import com.somniwave.app.ui.music.MusicViewModel
import com.somniwave.app.ui.onboarding.OnboardingContent
import com.somniwave.app.ui.onboarding.ReviewerLoginHost
import com.somniwave.app.ui.onboarding.OnboardingSurveyContent
import com.somniwave.app.ui.onboarding.SignUpContent
import com.somniwave.app.ui.onboarding.SplashContent
import com.somniwave.app.ui.onboarding.SPLASH_MIN_DISPLAY_MILLIS
import com.somniwave.app.util.MusicRecommendationRules
import com.somniwave.app.util.PersonalMusicEffect
import com.somniwave.app.domain.repository.SleepSessionRepository
import androidx.compose.runtime.produceState
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import com.somniwave.app.util.PreferencesKeys
import com.russhwolf.settings.ObservableSettings
import com.somniwave.app.enum_.LegalType
import org.koin.compose.koinInject
import com.somniwave.app.AppConfig
import com.somniwave.app.platform.AnalyticsEvent
import com.somniwave.app.platform.AnalyticsTracker
import com.somniwave.app.ui.paywall.PaywallContract
import com.somniwave.app.ui.paywall.PaywallTrigger
import com.somniwave.app.ui.paywall.PaywallContent
import com.somniwave.app.ui.paywall.PaywallViewModel
import com.somniwave.app.ui.report.ReportContent
import com.somniwave.app.ui.report.ReportContract
import com.somniwave.app.ui.report.ReportViewModel
import com.somniwave.app.ui.alarm.SleepSettingContent
import com.somniwave.app.ui.home.CustomBottomTabBar
import com.somniwave.app.ui.setting.WithdrawalReasonContent
import com.somniwave.app.ui.setting.WithdrawAlternative
import com.somniwave.app.ui.setting.WithdrawalConfirmDetailContent
import com.somniwave.app.ui.setting.SleepMeasurementGuideContent
import com.somniwave.app.ui.setting.ChatViewModel
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.ui.component.DialogAction
import com.somniwave.app.ui.component.DialogEmphasis
import com.somniwave.app.ui.component.MockDataBanner
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.common_confirm_short
import com.somniwave.app.resources.tracking_interrupted_session_title
import com.somniwave.app.resources.tracking_interrupted_session_message
import com.somniwave.app.resources.tracking_mic_permission_denied_title
import com.somniwave.app.resources.tracking_mic_permission_denied_message
import com.somniwave.app.resources.tracking_mic_permission_denied_action
import com.somniwave.app.resources.common_cancel
import com.somniwave.app.resources.guest_premium_login_confirm
import com.somniwave.app.resources.guest_premium_login_message
import com.somniwave.app.resources.guest_premium_login_title
import org.jetbrains.compose.resources.stringResource
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.tracking.TrackingContent
import com.somniwave.app.ui.tracking.TrackingContract
import com.somniwave.app.ui.tracking.TrackingViewModel
import com.somniwave.app.ui.onboarding.PermissionViewModel
import com.somniwave.app.ui.setting.LegalContent
import com.somniwave.app.ui.setting.LegalViewModel
import com.somniwave.app.ui.setting.AppInfoContent
import com.somniwave.app.ui.setting.MusicCreditsContent
import com.somniwave.app.ui.setting.OpenSourceLicensesContent
import com.somniwave.app.domain.model.User
import com.somniwave.app.domain.premium.PremiumGate
import com.somniwave.app.ui.setting.SettingContract
import com.somniwave.app.ui.setting.SettingViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.core.parameter.parametersOf
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import com.somniwave.app.resources.common_close
import com.somniwave.app.resources.notification_permission_continue_without
import com.somniwave.app.resources.notification_permission_open_settings
import com.somniwave.app.resources.notification_permission_optional_message
import com.somniwave.app.resources.notification_permission_optional_title
import com.somniwave.app.resources.permission_open_settings
import com.somniwave.app.resources.subscription_not_on_account_title
import com.somniwave.app.resources.subscription_not_on_account_message
import com.somniwave.app.resources.subscription_not_on_account_open
import com.somniwave.app.resources.survey_analysis_description
import com.somniwave.app.resources.survey_analysis_title
import com.somniwave.app.resources.tracking_mic_dialog_cancel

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
        val authViewModel = koinScreenModel<AuthViewModel>()
        // 심사관 로그인 트리거는 온보딩 시작 화면이나 설문 화면이 아닌 로그인 진입 화면에서만 허용한다.
        OnboardingContent(
            onStartSurvey = { navigator.push(OnboardingSurveyScreen) },
            onSkip = {
                analytics.track(AnalyticsEvent.OnboardingComplete(skipped = true))
                navigator.push(SignUpScreen)
            }
        )
        LaunchedEffect(Unit) {
            authViewModel.sendIntent(AuthContract.Intent.OnboardingShown)
            authViewModel.effect.collect { effect ->
                when (effect) {
                    is AuthContract.Effect.NavigateToHome -> navigator.replaceAll(HomeScreen())
                    is AuthContract.Effect.NavigateToSignUpLoading -> navigator.replaceAll(SignUpLoadingScreen)
                    else -> Unit
                }
            }
        }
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
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState by authViewModel.state.collectAsState()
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
                    answers["sleep_goal_minutes"]?.firstOrNull()?.let { minutes ->
                        settings.putString(PreferencesKeys.Onboarding.TARGET_SLEEP_MINUTES, minutes)
                    }
                    // 다시 설문을 진행한 경우 새 기상 시각을 최초 설정으로 적용한다.
                    settings.putBoolean(PreferencesKeys.Onboarding.TARGET_WAKE_TIME_APPLIED, false)
                    // 설문 답은 홈 음악 추천(MusicRecommendationRules.personalized)과 데모 리포트에서 읽어 쓴다.
                    analytics.track(AnalyticsEvent.OnboardingComplete(skipped = false))
                    // 답변 저장 후 별도 분석 중 화면을 거쳐 맞춤 결과를 보여 준다.
                    navigator.push(OnboardingAnalyzingScreen)
                }
            )
        LaunchedEffect(Unit) {
            authViewModel.sendIntent(AuthContract.Intent.OnboardingShown)
            authViewModel.effect.collect { effect ->
                when (effect) {
                    is AuthContract.Effect.NavigateToHome -> navigator.replaceAll(HomeScreen())
                    is AuthContract.Effect.NavigateToSignUpLoading -> navigator.replaceAll(SignUpLoadingScreen)
                    else -> Unit
                }
            }
        }
    }
}

/** 설문 결과를 정리하는 짧은 전환 화면. 로컬 답변을 저장한 뒤 분석 중임을 안내한다. */
@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalMaterial3Api
@ExperimentalSettingsApi
@InternalVoyagerApi
object OnboardingAnalyzingScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SleepTheme.background)
                .windowInsetsPadding(WindowInsets.systemBars),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 24.dp),
            ) {
                androidx.compose.material3.CircularProgressIndicator(color = SleepTheme.primary)
                Text(
                    text = org.jetbrains.compose.resources.stringResource(com.somniwave.app.resources.Res.string.survey_analysis_title),
                    style = MaterialTheme.typography.title,
                    color = SleepTheme.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = org.jetbrains.compose.resources.stringResource(com.somniwave.app.resources.Res.string.survey_analysis_description),
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(1_600)
            navigator.replace(OnboardingDiagnosisScreen)
        }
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
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState by authViewModel.state.collectAsState()
        val diagnosis = remember { readSurveyDiagnosis(settings) }
        OnboardingDiagnosisContent(
            diagnosis = diagnosis,
            onStart = { navigator.push(SignUpScreen) },
        )
        LaunchedEffect(Unit) {
            authViewModel.sendIntent(AuthContract.Intent.OnboardingShown)
            authViewModel.effect.collect { effect ->
                when (effect) {
                    is AuthContract.Effect.NavigateToHome -> navigator.replaceAll(HomeScreen())
                    is AuthContract.Effect.NavigateToSignUpLoading -> navigator.replaceAll(SignUpLoadingScreen)
                    else -> Unit
                }
            }
        }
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
    }.toMutableMap()
    answers["target_wake_time"] = settings
        .getStringOrNull(PreferencesKeys.Onboarding.surveyAnswerKey("target_wake_time"))
        .orEmpty().split(',').filter { it.isNotBlank() }.toSet()
    answers["sleep_goal_minutes"] = setOfNotNull(
        settings.getStringOrNull(PreferencesKeys.Onboarding.TARGET_SLEEP_MINUTES)
    )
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
        ReviewerLoginHost(authState = authState, onIntent = authViewModel::sendIntent) {
            SignUpContent(
                authState = authState,
                onGuestLogin = { authViewModel.sendIntent(AuthContract.Intent.GuestLoginClicked) },
                onSocialLogin = { authViewModel.sendIntent(AuthContract.Intent.SocialLoginClicked(it)) },
                onNavigateToTerms = { navigator.push(TermsScreen) },
                onNavigateToPrivacy = { navigator.push(PrivacyPolicyScreen) },
                onWithdrawnAccountRestore = {
                    authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountRestoreConfirmed)
                },
                onWithdrawnAccountStartNew = {
                    authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountStartNewConfirmed)
                },
                onWithdrawnAccountSupport = {
                    authViewModel.sendIntent(AuthContract.Intent.AlternativeSupportClicked)
                },
                onWithdrawnAccountDismiss = {
                    authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountDismissed)
                },
                onMessageShown = { authViewModel.sendIntent(AuthContract.Intent.MessageShown) },
            )
        }
        LaunchedEffect(Unit) {
            authViewModel.sendIntent(AuthContract.Intent.OnboardingShown)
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
        // 로그인 확인이 바로 끝나도 스플래시 애니메이션을 최소 시간만큼은 보여 준다(갑자기 바뀌지 않게).
        var minDisplayDone by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(SPLASH_MIN_DISPLAY_MILLIS)
            minDisplayDone = true
        }
        suspend fun awaitMinDisplay() {
            androidx.compose.runtime.snapshotFlow { minDisplayDone }.first { it }
        }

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
                    is AuthContract.Effect.NavigateToHome -> { awaitMinDisplay(); navigator.replaceAll(HomeScreen()) }
                    is AuthContract.Effect.NavigateToSignUpLoading -> { awaitMinDisplay(); navigator.replaceAll(SignUpLoadingScreen) }
                    else -> Unit
                }
            }
        }
        LaunchedEffect(authState.hasResolvedInitialAuthStatus, authState.isAuthenticated) {
            if (!authState.hasResolvedInitialAuthStatus) return@LaunchedEffect
            awaitMinDisplay()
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
        val homeReportState by reportViewModel.state.collectAsState()
        // "오늘의 추천" — 온보딩 "설문으로 본 나의 수면" 화면에서 보여 준 추천 음원을 그대로 쓴다.
        // 설문을 건너뛰었으면 기본 추천을 보여 준다.
        // 측정 기록이 생기면 최근 밤의 판정(잠들기 오래 걸림 등)과 설문 답을 함께 반영한다.
        // 예전에는 판정 자리에 빈 목록을 넘겨, 기록이 쌓여도 추천이 설문 결과 그대로였다.
        val latestRealReport = homeReportState.reportData?.takeIf { !homeReportState.isPreview }
        // 프리미엄: 최근 30일 기록에서 "들었더니 평소보다 잘 잔" 음원을 맨 앞에 올린다(PersonalMusicEffect).
        val sleepSessionRepository = koinInject<SleepSessionRepository>()
        val provenEffects by produceState(emptyList<PersonalMusicEffect.Effect>(), isUserPremium, latestRealReport?.sessionId) {
            value = if (!isUserPremium) emptyList() else runCatching {
                val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
                val nights = sleepSessionRepository
                    .getSessionByDateRange(today.minus(30, DateTimeUnit.DAY), today)
                    .longestPerDay()
                    .map { PersonalMusicEffect.Night(it.playedMusicName, it.sleepScore) }
                PersonalMusicEffect.helpfulTracks(nights)
            }.getOrDefault(emptyList())
        }
        val provenMusicNames = remember(provenEffects) { provenEffects.map { it.musicName } }
        val surveyMusicNames = remember(latestRealReport?.sessionId, provenMusicNames) {
            val findings = latestRealReport
                ?.let { data -> SleepAdviceAnalyzer.analyze(data).map { it.code } }
                .orEmpty()
            if (findings.isEmpty()) {
                (provenMusicNames + readSurveyDiagnosis(settings).recommendedMusic.ifEmpty {
                    MusicRecommendationRules.personalized(
                        emptyList(), emptyList(), limit = OnboardingDiagnosis.MAX_RECOMMENDED_MUSIC,
                    )
                }).distinct().take(OnboardingDiagnosis.MAX_RECOMMENDED_MUSIC)
            } else {
                MusicRecommendationRules.personalized(
                    findings, readSurveyAnswerKeys(settings), limit = OnboardingDiagnosis.MAX_RECOMMENDED_MUSIC,
                    provenFirst = provenMusicNames,
                )
            }
        }
        val recommendedMusic = remember(surveyMusicNames, musicState.musicList, latestRealReport?.sessionId) {
            val matchedCandidates = surveyMusicNames
                .mapNotNull { name -> musicState.musicList.find { it.musicName == name } }
                // 뇌파는 메인 트랙이 아니라 겹쳐 트는 레이어라 추천 카드에 올리지 않는다.
                .filter { it.category != MusicCategory.WAVE }
            // 규칙 매칭 결과가 1~2곡뿐이어도 홈 추천 영역이 비어 보이지 않도록 일반 카탈로그 곡으로 보충한다.
            val fallbackCandidates = musicState.musicList.filter { it.category != MusicCategory.WAVE }
            val candidates = (matchedCandidates + fallbackCandidates).distinctBy { it.musicName }
            // 추천 순서는 화면 재진입·페이월 왕복과 무관하게 유지한다.
            // 이전에는 실측 리포트가 없는 사용자에게 매번 shuffled()를 적용해
            // 잠긴 음원에서 페이월을 열었다가 돌아오면 추천 목록 순서가 바뀌었다.
            candidates.take(OnboardingDiagnosis.MAX_RECOMMENDED_MUSIC)
        }
        val permissionViewModel = koinScreenModel<PermissionViewModel>()
        // 측정 권한은 별도 가이드 화면에서 순서대로 요청한다. 알림은 선택 권한이므로
        // 마이크 권한 상태와 분리해 측정 진입 여부를 판정한다.
        // 프로세스가 강제 종료되어 지난 측정이 중단된 채로 다시 열렸을 때 한 번 안내한다.
        var showInterruptedSessionDialog by remember { mutableStateOf(false) }
        /**
         * 권한 확인이 끝나 실제로 측정을 시작해도 되는 지점에서 호출한다.
         * 첫 측정이라 수면 측정 가이드를 아직 보여준 적이 없으면, 바로 측정을 시작하는 대신
         * 가이드 화면으로 보낸다 — 그 화면의 확인 버튼이 플래그를 저장하고 측정을 시작한다.
         */
        fun beginTracking(musicName: String?) {
            val guideAlreadySeen = settings.getBoolean(PreferencesKeys.App.MEASUREMENT_GUIDE_SEEN, false)
            if (!guideAlreadySeen) {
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
            // 연속 탭 및 이미 열린 화면에서 중복 push를 막는다. commonMain에서는 Android Log를 호출하지 않는다.
            if (navigator.items.lastOrNull() != SleepSettingScreen) {
                navigator.push(SleepSettingScreen)
            }
        }

        /** 첫 측정에는 가이드를, 이후에는 누락된 권한 안내만 보여 준다. 알림은 거부해도 측정할 수 있다. */
        fun requestPermission(musicName: String?) {
            val current = permissionProbe.checkPermissionState()
            permissionViewModel.updatePermission(PermissionType.AUDIO, current.audio)
            permissionViewModel.updatePermission(PermissionType.NOTIFICATION, current.notification)
            val guideAlreadySeen = settings.getBoolean(PreferencesKeys.App.MEASUREMENT_GUIDE_SEEN, false)

            if (!guideAlreadySeen || !current.audio) {
                navigator.push(
                    SleepMeasurementGuideScreen(
                        startsTrackingOnConfirm = true,
                        musicName = musicName,
                        showGuideCards = !guideAlreadySeen,
                    )
                )
                return
            }
            beginTracking(musicName)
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
                        navigator.push(
                            SleepMeasurementGuideScreen(
                                startsTrackingOnConfirm = true,
                                showGuideCards = false,
                            )
                        )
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
        val storeLauncher = rememberStoreLauncher()
        var showSubscriptionNotOnAccount by remember { mutableStateOf(false) }
        LaunchedEffect(settingViewModel) {
            settingViewModel.effect.collect { effect ->
                when (effect) {
                    SettingContract.Effect.NavigateToPaywall -> navigator.push(PaywallScreen(trigger = PaywallTrigger.MY_PAGE))
                    SettingContract.Effect.NavigateToReview -> storeLauncher.requestReview()
                    is SettingContract.Effect.NavigateToSubscriptionManage -> storeLauncher.openSubscriptions(effect.productId)
                    SettingContract.Effect.NavigateToStorePage -> storeLauncher.openListing()
                    SettingContract.Effect.ShowSubscriptionNotOnThisAccount -> showSubscriptionNotOnAccount = true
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
                        // 신규 가입 혜택 카운트다운(잠긴 영역 위). 구독하면 서버가 자격 없음으로 돌려준다.
                        LaunchedEffect(isGuest, isUserPremium) {
                            if (!isUserPremium) reportViewModel.sendIntent(ReportContract.Intent.LoadEarlyBird(isGuest))
                        }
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
                            recommendedMusic = recommendedMusic.firstOrNull(),
                            onSetRecommendedMusic = { track ->
                                musicViewModel.sendIntent(MusicContract.Intent.MusicSelected(track, isAutoPlay = false))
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
                        onNavigateToLogin = { navigator.push(LoginBenefitsScreen) },
                        onNavigateToAccountSetting = { navigator.push(AccountSettingScreen) },
                        onNavigateToSleepSetting = { navigateToSleepSetting() },
                        onWithdrawnAccountRestore = {
                            authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountRestoreConfirmed)
                        },
                        onWithdrawnAccountStartNew = {
                            authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountStartNewConfirmed)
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
                        // 맨 앞 추천이 "들었더니 잘 잔" 음원이면 몇 밤을 비교했는지 함께 보여 준다.
                        recommendationEffect = provenEffects.firstOrNull { it.musicName == recommendedMusic.firstOrNull()?.musicName },
                        elapsedSleepMusicSeconds = musicViewModel.elapsedSleepMusicSeconds.collectAsState().value,
                        onLockedTrackClicked = onLockedTrackClicked,
                        onStartTracking = { musicName -> requestPermission(musicName) },
                        onMusicSelected = { music -> musicViewModel.sendIntent(MusicContract.Intent.MusicSelected(music)) },
                        onToggleFavorite = { music -> musicViewModel.sendIntent(MusicContract.Intent.ToggleFavorite(music)) },
                        onNavigateToSleepSetting = { navigateToSleepSetting() },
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

        if (showSubscriptionNotOnAccount) {
            CustomDialog(
                onDismissRequest = { showSubscriptionNotOnAccount = false },
                title = stringResource(Res.string.subscription_not_on_account_title),
                message = stringResource(Res.string.subscription_not_on_account_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.subscription_not_on_account_open),
                    emphasis = DialogEmphasis.Filled,
                    onClick = {
                        showSubscriptionNotOnAccount = false
                        storeLauncher.openSubscriptions(null)
                    },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_close),
                    onClick = { showSubscriptionNotOnAccount = false },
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
                        // 알람 시각이 되어 자동으로 깨운 경우 — 기상 화면으로 이동(이미 떠 있으면 다시 쌓지 않는다).
                        if (navigator.lastItem != WakeUpScreen) navigator.push(WakeUpScreen)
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
        Box(modifier = Modifier.fillMaxSize()) {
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
            onNavigateToWakeUp = {
                if (navigator.lastItem != WakeUpScreen) navigator.push(WakeUpScreen)
            },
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
                    // 측정 시간이 기준 미만이면 리포트 대신 홈으로 간다. 이 분기가 없어서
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
        LaunchedEffect(Unit) {
            alarmViewModel.effect.collect { effect ->
                when (effect) {
                    is AlarmContract.Effect.NavigateToHome -> navigator.pop()
                    // 무료 사용자가 잠긴 스마트 알람을 눌렀다.
                    is AlarmContract.Effect.NavigateToPaywall -> navigator.push(PaywallScreen(trigger = PaywallTrigger.SMART_ALARM))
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
            onToggleVibration = { alarmViewModel.sendIntent(AlarmContract.Intent.ToggleVibration) },
            onToggleSmartAlarm = { alarmViewModel.sendIntent(AlarmContract.Intent.ToggleSmartAlarm) },
            onSelectSmartAlarmRange = {
                alarmViewModel.sendIntent(
                    AlarmContract.Intent.SelectSmartAlarmRange(it)
                )
            },
            onToggleSleepReminder = { alarmViewModel.sendIntent(AlarmContract.Intent.ToggleSleepReminder(it)) },
            onStopAlarmPreview = { alarmViewModel.sendIntent(AlarmContract.Intent.StopAlarmPreview) },
            onBackClick = { navigator.pop() },
        )
    }
}
/** 마이페이지 게스트 → 로그인 혜택과 소셜 로그인 버튼(12-10 분리). */
@ExperimentalTime
@ExperimentalMaterial3Api
@ExperimentalCoroutinesApi
@ExperimentalSettingsApi
@InternalVoyagerApi
object LoginBenefitsScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState by authViewModel.state.collectAsState()
        LaunchedEffect(Unit) {
            authViewModel.effect.collect { effect ->
                when (effect) {
                    // 로그인하면 마이페이지로 돌아간다(이 화면은 스택에서 뺀다).
                    is AuthContract.Effect.NavigateToHome -> navigator.replaceWithHome(HomeTab.MYPAGE)
                    is AuthContract.Effect.NavigateToSignUpLoading -> navigator.replaceAll(SignUpLoadingScreen)
                    else -> Unit
                }
            }
        }
        LoginBenefitsContent(
            authState = authState,
            onSocialLogin = { authViewModel.sendIntent(AuthContract.Intent.SocialLoginClicked(it)) },
            onNavigateToTerms = { navigator.push(TermsScreen) },
            onNavigateToPrivacy = { navigator.push(PrivacyPolicyScreen) },
            onBackClick = { navigator.pop() },
            onMessageShown = { authViewModel.sendIntent(AuthContract.Intent.MessageShown) },
            onWithdrawnAccountRestore = { authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountRestoreConfirmed) },
            onWithdrawnAccountDismiss = { authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountDismissed) },
            onWithdrawnAccountStartNew = { authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountStartNewConfirmed) },
            onWithdrawnAccountSupport = { authViewModel.sendIntent(AuthContract.Intent.AlternativeSupportClicked) },
        )
    }
}

/** 계정 설정 화면(로그인 수단, 측정 기록 달력, 데이터 초기화, 로그아웃·탈퇴). */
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
                    // 로그아웃 뒤 마이페이지. push 하면 계정 설정이 스택에 남아 뒤로가기로 다시 열렸다.
                    is AuthContract.Effect.NavigateToHome -> navigator.replaceWithHome(HomeTab.MYPAGE)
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
            onSocialLogin = { authViewModel.sendIntent(AuthContract.Intent.SocialLoginClicked(it)) },
            onSocialDisConnect = { authViewModel.sendIntent(AuthContract.Intent.DisconnectRequested(it)) },
            onDisconnectConfirmed = { authViewModel.sendIntent(AuthContract.Intent.SocialDisConnectClicked(it)) },
            onDisconnectConfirmDismiss = { authViewModel.sendIntent(AuthContract.Intent.DisconnectConfirmDismissed) },
            onDisconnectErrorDismiss = { authViewModel.sendIntent(AuthContract.Intent.DisconnectErrorDismissed) },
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
            onWithdrawnAccountStartNew = {
                authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountStartNewConfirmed)
            },
            onWithdrawnAccountSupport = {
                authViewModel.sendIntent(AuthContract.Intent.AlternativeSupportClicked)
            },
            onBackClick = { navigator.pop() },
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
                        navigator.replaceWithHome(HomeTab.MYPAGE)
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
                        WithdrawAlternative.FEEDBACK -> AuthContract.Intent.AlternativeSupportClicked
                        WithdrawAlternative.PAUSE -> AuthContract.Intent.LogoutClicked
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

        WithdrawalConfirmDetailContent(
            authState = authState,
            onWithdrawClick = {
                authViewModel.sendIntent(AuthContract.Intent.WithdrawConfirmed)
            },
            onMessageShown = { authViewModel.sendIntent(AuthContract.Intent.MessageShown) },
            onBackClick = { navigator.pop() },
            onWithdrawComplete = { navigator.replaceAll(OnboardingScreen) },
        )
    }
}

/**
 * 수면 측정 가이드 및 권한 요청 화면. 첫 진입에서는 준비 카드 3개를 보여주고, 이후에는
 * 필요한 권한 안내만 표시한다. 마이크는 필수이며 알림은 선택 사항이다.
 * 측정 시작 effect는 이 화면에서 직접 수집해 화면 전환을 놓치지 않는다.
 */
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalCoroutinesApi
@ExperimentalSettingsApi
@InternalVoyagerApi
data class SleepMeasurementGuideScreen(
    private val startsTrackingOnConfirm: Boolean = false,
    private val musicName: String? = null,
    /** 첫 진입에서만 준비 카드 3개를 노출한다. */
    private val showGuideCards: Boolean = true,
) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val trackingViewModel = koinScreenModel<TrackingViewModel>()
        val trackingState by trackingViewModel.state.collectAsState()
        val settings = koinInject<ObservableSettings>()
        val permissionViewModel = koinScreenModel<PermissionViewModel>()

        var micGranted by remember { mutableStateOf(false) }
        var notificationGranted by remember { mutableStateOf(false) }
        var permissionsLoaded by remember { mutableStateOf(false) }
        var hasPendingStart by remember { mutableStateOf(false) }
        var micRequestInFlight by remember { mutableStateOf(false) }
        var notificationRequestInFlight by remember { mutableStateOf(false) }
        var notificationRequested by remember { mutableStateOf(false) }
        var showMicDisclosure by remember { mutableStateOf(false) }
        var showNotificationDenied by remember { mutableStateOf(false) }
        var micDenialCount by remember { mutableIntStateOf(settings.getInt(PreferencesKeys.App.MICROPHONE_PERMISSION_DENIAL_COUNT, 0)) }
        var micSettingsPending by remember { mutableStateOf(false) }

        val permissionProbe = rememberPermissionHandler { type, granted ->
            permissionViewModel.updatePermission(type, granted)
            when (type) {
                PermissionType.AUDIO -> {
                    micRequestInFlight = false
                    micGranted = granted
                    if (granted) {
                        micDenialCount = 0
                        settings.putInt(PreferencesKeys.App.MICROPHONE_PERMISSION_DENIAL_COUNT, 0)
                    } else {
                        micDenialCount += 1
                        settings.putInt(PreferencesKeys.App.MICROPHONE_PERMISSION_DENIAL_COUNT, micDenialCount)
                        showMicDisclosure = true
                    }
                }
                PermissionType.NOTIFICATION -> {
                    notificationRequestInFlight = false
                    notificationGranted = granted
                    if (!granted) showNotificationDenied = true
                }
                PermissionType.EXACT_ALARM -> Unit
            }
        }

        fun startTracking() {
            settings.putBoolean(PreferencesKeys.App.MEASUREMENT_GUIDE_SEEN, true)
            trackingViewModel.sendIntent(
                TrackingContract.Intent.StartTracking(trackingState.durationMillis, musicName)
            )
        }

        LaunchedEffect(permissionProbe) {
            val state = permissionProbe.checkPermissionState()
            micGranted = state.audio
            notificationGranted = state.notification
            permissionsLoaded = true
            permissionViewModel.updatePermission(PermissionType.AUDIO, state.audio)
            permissionViewModel.updatePermission(PermissionType.NOTIFICATION, state.notification)
        }
        OnAppResumed {
            val current = permissionProbe.checkPermissionState()
            micGranted = current.audio
            notificationGranted = current.notification
            permissionsLoaded = true
            permissionViewModel.updatePermission(PermissionType.AUDIO, current.audio)
            permissionViewModel.updatePermission(PermissionType.NOTIFICATION, current.notification)
            if (micSettingsPending) {
                micSettingsPending = false
                if (current.audio) {
                    micDenialCount = 0
                    settings.putInt(PreferencesKeys.App.MICROPHONE_PERMISSION_DENIAL_COUNT, 0)
                } else {
                    hasPendingStart = false
                    showMicDisclosure = true
                }
            }
        }

        // 첫 가이드 이후에는 카드 전체를 다시 띄우지 않는다. 필수 마이크 권한만 즉시 안내한다.
        LaunchedEffect(showGuideCards, permissionsLoaded, micGranted) {
            if (!showGuideCards && permissionsLoaded && !micGranted) {
                showMicDisclosure = true
            }
        }

        LaunchedEffect(
            hasPendingStart,
            micGranted,
            notificationGranted,
            micRequestInFlight,
            notificationRequestInFlight,
            notificationRequested,
            showGuideCards,
        ) {
            if (!startsTrackingOnConfirm || !hasPendingStart || micRequestInFlight || notificationRequestInFlight) return@LaunchedEffect
            when {
                !micGranted -> showMicDisclosure = true
                // 선택 권한인 알림은 첫 가이드에서만 요청한다. 이후 측정에는 권한 안내를 반복하지 않는다.
                showGuideCards && !notificationGranted && !notificationRequested -> {
                    notificationRequested = true
                    notificationRequestInFlight = true
                    permissionProbe.request(PermissionType.NOTIFICATION)
                }
                showGuideCards && !notificationGranted -> showNotificationDenied = true
                else -> {
                    hasPendingStart = false
                    startTracking()
                }
            }
        }

        LaunchedEffect(trackingViewModel, startsTrackingOnConfirm) {
            if (startsTrackingOnConfirm) {
                trackingViewModel.effect.collect { effect ->
                    if (effect is TrackingContract.Effect.NavigateToTracking) {
                        navigator.push(TrackingScreen(effect.durationMillis, effect.sessionId))
                    }
                }
            }
        }

        SleepMeasurementGuideContent(
            onBackClick = { navigator.pop() },
            showStartButton = startsTrackingOnConfirm,
            showGuideCards = showGuideCards,
            micGranted = micGranted,
            onConfirm = {
                val current = permissionProbe.checkPermissionState()
                micGranted = current.audio
                notificationGranted = current.notification
                hasPendingStart = true
                if (!current.audio) showMicDisclosure = true
            },
        )

        if (showMicDisclosure) {
            CustomDialog(
                onDismissRequest = {
                    showMicDisclosure = false
                    hasPendingStart = false
                },
                title = stringResource(Res.string.permission_disclosure_title),
                message = stringResource(Res.string.permission_disclosure_mic_desc),
                confirm = DialogAction(
                    text = stringResource(Res.string.permission_disclosure_continue),
                    emphasis = DialogEmphasis.Filled,
                    onClick = {
                        showMicDisclosure = false
                        if (micDenialCount >= 2) {
                            micSettingsPending = true
                            permissionProbe.openAppSettings()
                        } else {
                            micRequestInFlight = true
                            permissionProbe.request(PermissionType.AUDIO)
                        }
                    },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.tracking_mic_dialog_cancel),
                    onClick = {
                        showMicDisclosure = false
                        hasPendingStart = false
                    },
                ),
            )
        }

        if (showNotificationDenied) {
            CustomDialog(
                onDismissRequest = { },
                dismissible = false,
                title = stringResource(Res.string.notification_permission_optional_title),
                message = stringResource(Res.string.notification_permission_optional_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.notification_permission_open_settings),
                    emphasis = DialogEmphasis.Filled,
                    onClick = {
                        showNotificationDenied = false
                        hasPendingStart = false
                        permissionProbe.openNotificationSettings()
                    },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.notification_permission_continue_without),
                    onClick = {
                        showNotificationDenied = false
                        hasPendingStart = false
                        startTracking()
                    },
                ),
            )
        }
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
    /** 로그인 CTA 이후 신규 가입이 끝난 경우 상품 조회 완료 즉시 결제를 이어 간다. */
    val autoCheckoutAfterLoad: Boolean = false,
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
        // 예전에는 확인 대화상자 → 마이페이지로 보냈다. 이제 이 자리에서 바로 카카오·구글 로그인 시트를 연다.
        var showLoginRequired by remember { mutableStateOf(false) }
        var pendingCheckoutAfterLogin by remember { mutableStateOf(autoCheckoutAfterLoad) }
        val loginSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val chatViewModel = koinScreenModel<ChatViewModel>()
        val authViewModel = koinScreenModel<AuthViewModel>()
        val authState by authViewModel.state.collectAsState()
        // 로그인 결과: 기존 회원이면 시트를 닫고 페이월을 다시 불러 바로 결제를 이어 가게 한다.
        // 새 가입이면 원래 흐름(가입 로딩 → 페이월)을 따른다.
        LaunchedEffect(authViewModel) {
            authViewModel.effect.collect { effect ->
                when (effect) {
                    is AuthContract.Effect.NavigateToHome -> {
                        // 결제 CTA에서 열린 로그인 시트였다면, 로그인 성공 후 페이월 버튼을 다시 누르게 하지 않고
                        // 상품 정보를 갱신한 뒤 결제 흐름을 한 번 자동으로 이어 간다.
                        val shouldResumeCheckout = showLoginRequired
                        showLoginRequired = false
                        if (shouldResumeCheckout) pendingCheckoutAfterLogin = true
                        paywallViewModel.sendIntent(PaywallContract.Intent.LoadPaywall)
                    }
                    is AuthContract.Effect.NavigateToSignUpLoading -> {
                        val shouldResumeCheckout = showLoginRequired
                        showLoginRequired = false
                        if (shouldResumeCheckout) {
                            // CTA 로그인 과정에서 신규 가입까지 이어졌다면 가입 완료 후 대기 화면을 거치지 않고
                            // 페이월 상품 조회와 동시에 결제 시트를 연다.
                            navigator.replaceAll(
                                PaywallScreen(
                                    fromSignUp = true,
                                    trigger = PaywallTrigger.SIGN_UP,
                                    autoCheckoutAfterLoad = true,
                                )
                            )
                        } else {
                            navigator.replaceAll(SignUpLoadingScreen)
                        }
                    }
                    else -> Unit
                }
            }
        }
        // 로그인 실패 안내는 페이월 스낵바로.
        LaunchedEffect(authState.message) {
            val message = authState.message ?: return@LaunchedEffect
            if (authState.isMessageInfo) snackbarHostState.showInfo(message) else snackbarHostState.showError(message)
            authViewModel.sendIntent(AuthContract.Intent.MessageShown)
        }
        LaunchedEffect(Unit) {
            paywallViewModel.sendIntent(PaywallContract.Intent.Viewed(trigger))
            paywallViewModel.sendIntent(PaywallContract.Intent.LoadPaywall)
        }
        LaunchedEffect(pendingCheckoutAfterLogin, state.isLoading, state.isGuest, state.products.size) {
            if (pendingCheckoutAfterLogin && !state.isLoading && !state.isGuest && state.products.isNotEmpty()) {
                pendingCheckoutAfterLogin = false
                paywallViewModel.sendIntent(PaywallContract.Intent.SubscribeClicked)
            }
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
                onDismissEarlyBirdExpired = {
                    paywallViewModel.sendIntent(PaywallContract.Intent.DismissEarlyBirdExpired)
                },
                fromSignUp = fromSignUp,
            )
            // 결제 실패 같은 에러는 화면 안 경고 상자(errorMessage)로 보이고, 여기는 구독·복원 결과 같은 안내만 온다.
            SleepSnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
            )
        }
        // 탈퇴한 계정으로 로그인하면 마이페이지로 보내지 않고 로그인 시트만 닫은 뒤 이 화면에서 안내한다.
        // 8~30일 복구에 성공하면 NavigateToHome 이 와서 위 로직대로 페이월을 다시 불러온다.
        LaunchedEffect(authState.withdrawnAccountMessage) {
            if (authState.withdrawnAccountMessage != null && showLoginRequired) {
                loginSheetState.hide()
                showLoginRequired = false
            }
        }
        authState.withdrawnAccountMessage?.takeIf { !showLoginRequired }?.let { message ->
            WithdrawnAccountDialog(
                type = authState.withdrawnAccountType,
                message = message,
                onDismiss = { authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountDismissed) },
                onRestore = { authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountRestoreConfirmed) },
                onStartNew = { authViewModel.sendIntent(AuthContract.Intent.WithdrawnAccountStartNewConfirmed) },
                onEmergencySupport = { chatViewModel.openChat() },
            )
        }
        if (showLoginRequired) {
            SleepBottomSheet(
                onDismissRequest = { showLoginRequired = false },
                sheetState = loginSheetState,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp)
                        .padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.guest_premium_login_title),
                        style = MaterialTheme.typography.title,
                        color = SleepTheme.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(Res.string.guest_premium_login_message),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    LoginButton(
                        method = AuthMethod.Member(provider = AuthProvider.KAKAO),
                        onClick = { authViewModel.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.KAKAO)) },
                    )
                    LoginButton(
                        method = AuthMethod.Member(provider = AuthProvider.GOOGLE),
                        onClick = { authViewModel.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.GOOGLE)) },
                    )
                }
            }
        }
    }
}
/** 앱 정보 화면(오픈소스 라이선스). 버전 정보는 마이페이지 행에서 보여준다. */
object AppInfoScreen : Screen {
    @OptIn(ExperimentalTime::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val settingViewModel = koinScreenModel<SettingViewModel>()
        val state by settingViewModel.state.collectAsState()
        val storeLauncher = rememberStoreLauncher()
        // 들어올 때마다 서버 최신 버전과 비교한다(예전 마이페이지 "버전 정보" 행이 하던 일).
        LaunchedEffect(Unit) { settingViewModel.sendIntent(SettingContract.Intent.CheckLatestVersion) }
        LaunchedEffect(settingViewModel) {
            settingViewModel.effect.collect { effect ->
                if (effect == SettingContract.Effect.NavigateToStorePage) storeLauncher.openListing()
            }
        }
        val uriHandler = LocalUriHandler.current
        AppInfoContent(
            state = state,
            onVersionClick = { settingViewModel.sendIntent(SettingContract.Intent.OpenStorePage) },
            onTermsClick = { navigator.push(TermsScreen) },
            onPrivacyClick = { navigator.push(PrivacyPolicyScreen) },
            onOpenSourceLicensesClick = { navigator.push(OpenSourceLicensesScreen) },
            onMusicCreditsClick = { navigator.push(MusicCreditsScreen) },
            onSupportClick = { runCatching { uriHandler.openUri("mailto:contact@somniwave-official.com") } },
            onBackClick = { navigator.pop() },
        )
    }
}
/** 앱에 사용된 오픈소스 라이선스 목록을 별도 화면으로 제공한다. */
object OpenSourceLicensesScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        OpenSourceLicensesContent(onBackClick = { navigator.pop() })
    }
}

/** 앱에 포함된 수면 음원의 원본 출처·라이선스 표시 화면. */
object MusicCreditsScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        MusicCreditsContent(onBackClick = { navigator.pop() })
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

/**
 * 홈([tab])으로 돌아간다. 새 HomeScreen 을 쌓지 않도록 기존 홈까지 되돌린 뒤 그 자리를 바꾸고,
 * 스택에 홈이 없으면 통째로 바꾼다. 로그아웃·탈퇴 대안처럼 지나온 화면으로 뒤로가기가 돌아가면 안 될 때 쓴다.
 */
@OptIn(ExperimentalTime::class, ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class, ExperimentalSettingsApi::class,
    InternalVoyagerApi::class
)
private fun Navigator.replaceWithHome(tab: HomeTab) {
    val home = HomeScreen(initialTab = tab)
    if (items.any { it is HomeScreen }) {
        popUntil { it is HomeScreen }
        replace(home)
    } else {
        replaceAll(home)
    }
}
