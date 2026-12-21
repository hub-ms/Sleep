
package com.somniwave.app.ui.auth

import com.somniwave.app.util.SleepSessionUtil.sleepScore
import com.somniwave.app.util.SleepSessionUtil.longestPerDay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.somniwave.app.resources.auth_withdrawn_body_7days
import com.somniwave.app.resources.auth_withdrawn_body_8_30days
import com.somniwave.app.resources.auth_withdrawn_body_after_30days
import com.somniwave.app.resources.auth_withdrawn_unknown
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.number
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalDate
import com.somniwave.app.util.FailureReason
import com.somniwave.app.util.classifyFailure
import org.jetbrains.compose.resources.StringResource
import com.somniwave.app.resources.error_reason_network
import com.somniwave.app.resources.auth_connect_failed
import com.somniwave.app.resources.account_disconnect_pending_sync
import com.somniwave.app.resources.account_disconnect_switched
import com.somniwave.app.resources.account_disconnect_done
import com.somniwave.app.resources.auth_provider_kakao
import com.somniwave.app.resources.auth_provider_google
import com.somniwave.app.resources.reviewer_login_failed
import com.somniwave.app.resources.reviewer_login_too_many
import com.somniwave.app.resources.reviewer_read_only
import com.somniwave.app.data.remote.api.ApiHttpException
import com.somniwave.app.resources.error_reason_unauthorized
import com.somniwave.app.resources.error_reason_server
import com.somniwave.app.resources.error_reason_local
import com.somniwave.app.resources.error_reason_unknown
import com.russhwolf.settings.ObservableSettings
import com.somniwave.app.data.remote.api.LastAuthMethodError
import com.somniwave.app.data.remote.api.WithdrawnAccountError
import com.somniwave.app.domain.model.AuthStatus
import com.somniwave.app.domain.model.User
import com.somniwave.app.domain.model.BillingPurchaseState
import com.somniwave.app.domain.repository.AuthRepository
import com.somniwave.app.domain.repository.BillingRepository
import com.somniwave.app.domain.repository.SleepSessionRepository
import com.somniwave.app.domain.repository.TokenRepository
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.data.remote.dto.response.AuthInfoResponse
import com.somniwave.app.platform.ChatSupportManager
import com.somniwave.app.platform.PlayBillingManager
import com.somniwave.app.platform.CrashReporter
import com.somniwave.app.platform.SocialAuthException
import com.somniwave.app.platform.SocialAuthService
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.auth_disconnect_failed
import com.somniwave.app.resources.auth_disconnect_unavailable
import com.somniwave.app.resources.auth_login_failed
import com.somniwave.app.resources.auth_reset_data_failed
import com.somniwave.app.resources.auth_social_failed
import com.somniwave.app.resources.account_reset_data_success
import com.somniwave.app.resources.auth_session_expired
import com.somniwave.app.resources.auth_withdraw_failed
import com.somniwave.app.ui.common.AppScopedScreenModel
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import com.somniwave.app.util.PreferencesKeys.App.PENDING_SIGNUP_PAYWALL
import com.somniwave.app.util.PreferencesKeys.Auth.LAST_USED_PROVIDER
import io.github.aakira.napier.Napier
import org.jetbrains.compose.resources.getString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import com.somniwave.app.data.auth.LocalProfileStore
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

/** 로그인·계정 연결·닉네임·탈퇴·데이터 초기화를 처리하는 ViewModel. 로그인 상태는 저장소의 흐름을 구독해 따른다. */
class AuthViewModel(
    private val authRepository: AuthRepository,
    private val socialAuthService: SocialAuthService,
    private val settings: ObservableSettings,
    private val chatSupportManager: ChatSupportManager,
    private val crashReporter: CrashReporter,
    private val tokenRepository: TokenRepository,
    private val sleepSessionRepository: SleepSessionRepository,
    private val playBillingManager: PlayBillingManager,
    private val billingRepository: BillingRepository,
    /** 게스트 닉네임·회원번호. DI 는 싱글턴을 넘긴다(저장소와 같은 인스턴스여야 값이 맞는다). */
    private val localProfileStore: LocalProfileStore = LocalProfileStore(settings),
    /** 심사관 로그인을 열지 서버에 묻는다(`AppConfigApi`). 기본값(테스트)은 항상 닫힘. */
    private val fetchReviewerLoginEnabled: suspend () -> Boolean = { false },
    scope: CoroutineScope? = null,
) : AppScopedScreenModel(scope) {
    private val _state = MutableStateFlow(
        AuthContract.State(
            lastUsedProvider = runCatching {
                settings.getStringOrNull(LAST_USED_PROVIDER)?.let { AuthProvider.valueOf(it) }
            }.getOrNull()
        )
    )
    val state = _state.asStateFlow()

    // 버퍼 없는 기본 SharedFlow였을 때는, 카카오/구글 로그인이 외부 앱(카카오톡 전환, 구글 계정
    // 선택 picker)을 거치며 화면이 잠깐 recompose되는 사이 구독이 끊겼다 다시 붙는 타이밍에
    // NavigateToHome emit이 그대로 유실됐다. 로그인 자체(state)는 반영되는데 "홈으로 이동"만
    // 안 일어나던 원인. 버퍼를 둬서 구독자가 없는 순간에 emit돼도 다음 구독 시작 시 바로 전달한다.
    private val _effect = MutableSharedFlow<AuthContract.Effect>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val effect = _effect.asSharedFlow()

    private val _intentChannel = Channel<AuthContract.Intent>(Channel.BUFFERED)
    init {
        _intentChannel.receiveAsFlow()
            .onEach { processIntent(it) }
            .launchIn(modelScope)
        observeAuthStatusPipeline()
        observeLocalProfile()
    }

    /** 회원번호를 화면 상태로 옮긴다(로그인 응답·계정 조회 때 바뀐다). */
    private fun observeLocalProfile() {
        modelScope.launch {
            val guestNumber = withContext(Dispatchers.Default) { localProfileStore.guestMemberNumber() }
            _state.update { it.copy(guestMemberNumber = guestNumber) }
        }
        localProfileStore.memberNumber.onEach { number ->
            _state.update { it.copy(memberNumber = number) }
        }.launchIn(modelScope)
    }
    /** 저장소의 로그인 상태 흐름을 화면 상태로 옮긴다. 로그인 전환 시 크래시 리포터 사용자 ID와 연결 수단도 갱신한다. */
    private fun observeAuthStatusPipeline() {
        authRepository.observeAuthStatus()
            .onEach { authStatus ->
                // SplashScreen이 "세션 복원 중"과 "복원 끝났고 게스트"를 구분할 수 있게, 파이프라인이
                // 몇 번째 상태든 한 번이라도 흘렀다는 사실 자체를 기록한다.
                _state.update { it.copy(hasResolvedInitialAuthStatus = true) }
                logAuthStateTransition(authStatus)
                when (authStatus) {
                    is AuthStatus.Loading -> {
                        _state.update { it.copy(isLoading = false) }
                    }

                    is AuthStatus.LoggedIn -> {
                        val wasAuthenticated = _state.value.isAuthenticated
                        _state.update {
                            it.copy(
                                // 새로 로그인했으면 지난 탈퇴의 DONE 을 지운다(이번 계정의 탈퇴 흐름과 무관).
                                withdrawStep = if (wasAuthenticated) it.withdrawStep else WithdrawStep.NONE,
                                isAuthenticated = true,
                                isLoading = false,
                                user = authStatus.user,
                                // 연결 수단은 로컬 캐시에서 알 수 없다. 서버에 물어보기 전까지는
                                // "지금 로그인한 수단 하나는 분명히 연결돼 있다"까지만 안다.
                                //
                                // 예전에는 여기서 user.connectedProviders(아무도 채우지 않아 항상 빈
                                // 집합) + authStatus.provider 를 넣었다. 이 Flow 는 유저 행이 바뀔
                                // 때마다 다시 흐르므로, 방금 연결한 수단이 조용히 지워지고 방금 해제한
                                // 수단이 되살아났다. 집합이 1개로 고정되는 바람에 해제 버튼이 계속
                                // 비활성(눌러도 무반응)이기도 했다.
                                connectedProviders = it.connectedProviders + authStatus.provider,
                                lastUsedProvider = authStatus.provider,
                                userType = User.AuthInfo.Member(
                                    memberEmail = authStatus.user.email.orEmpty(),
                                    authId = authStatus.user.userId.toString(),
                                    provider = authStatus.provider
                                )
                            )
                        }
                        settings.putString(LAST_USED_PROVIDER, authStatus.provider.name)
                        // 크래시 리포트를 어떤 사용자의 것인지 구분할 수 있게 한다(PII 아닌 opaque id만).
                        crashReporter.setUserId(authStatus.user.userId.toString())
                        // 로그인 "전환" 시에만 홈으로 보낸다. 이 Flow는 로컬 유저 테이블을 보고 있어
                        // 프로필 갱신처럼 유저 행이 바뀔 때마다 LoggedIn을 다시 흘리는데, 그때마다
                        // emit하면 프로필 수정 직후 화면이 홈으로 튄다.
                        // 연결 수단 조회도 같은 이유로 전환 때만 한다(계정 화면은 들어올 때 따로 묻는다).
                        //
                        // 🐛 버그 수정: refreshConnectedProviders()/restorePendingPurchases()가 네트워크
                        // 호출이라 끝날 때까지(수 초) emitPostLoginNavigation()이 막혀 있었다. 그사이
                        // SplashScreen은 900ms 타임아웃만 보고 먼저 온보딩으로 가 버리고, 뒤늦게 온
                        // NavigateToHome effect는 그 순간 구독자가 없어 유실됐다 — 로그인은 성공했는데
                        // 화면은 로그인 화면에 멈춰 있던 원인. 네비게이션을 먼저 emit하고, 두 백그라운드
                        // 작업은 화면 전환을 막지 않도록 별도 코루틴으로 분리한다.
                        if (!wasAuthenticated) {
                            emitPostLoginNavigation()
                            modelScope.launch {
                                refreshConnectedProviders()
                                restorePendingPurchases()
                                // 오프라인이었거나 서버 장애로 못 올린 수면 기록을 다시 올린다.
                                runCatching { sleepSessionRepository.syncPendingSessions() }
                                    .onFailure { Napier.w("대기 중인 수면 기록 동기화 실패: ${it.message}") }
                                // 다시 로그인했거나 기기를 바꿨으면 로컬이 비어 있다. 서버 백업으로 채운다.
                                sleepSessionRepository.restoreFromServer().onSuccess { restored ->
                                    if (restored > 0) {
                                        refreshSleepCalendar()
                                        _effect.emit(AuthContract.Effect.DataResetCompleted)
                                    }
                                }
                            }
                        }
                    }

                    is AuthStatus.NotLoggedIn -> {
                        _state.update {
                            it.copy(
                                isAuthenticated = false,
                                isLoading = false,
                                userType = User.AuthInfo.Guest,
                                // 로그아웃한 계정의 연결 수단이 다음 로그인으로 새지 않게 비운다.
                                connectedProviders = emptySet(),
                            )
                        }
                        crashReporter.setUserId(null)
                    }

                    is AuthStatus.TokenExpired -> {
                        _state.update {
                            it.copy(
                                isAuthenticated = false,
                                isLoading = false,
                                userType = User.AuthInfo.Guest,
                                message = getString(Res.string.auth_session_expired)
                            )
                        }
                        crashReporter.setUserId(null)
                    }
                }
            }.launchIn(modelScope)
    }

    private var lastQaAuthState: String? = null

    /** 인증 상태가 실제로 바뀔 때만 QA 로그를 남긴다(유저 행 갱신으로 같은 상태가 반복 방출됨). */
    private fun logAuthStateTransition(authStatus: AuthStatus) {
        // release 는 R8 로 클래스명이 난독화되므로 simpleName 대신 고정 문자열을 쓴다.
        val name = when (authStatus) {
            is AuthStatus.Loading -> "Loading"
            is AuthStatus.LoggedIn -> "LoggedIn"
            is AuthStatus.NotLoggedIn -> "NotLoggedIn"
            is AuthStatus.TokenExpired -> "TokenExpired"
        }
        if (name == lastQaAuthState) return
        val from = lastQaAuthState ?: "initial"
        lastQaAuthState = name
        val userId = (authStatus as? AuthStatus.LoggedIn)?.user?.userId
        QaLog.log(QaEvent.AUTH_STATE, "from" to from, "to" to name, "userId" to userId)
    }

    /**
     * 로그인 성공 직후의 목적지를 고른다.
     *
     * 방금 가입한 사용자는 홈이 아니라 가입 로딩 화면으로 보낸다(이어서 페이월).
     * 플래그는 응답을 저장하는 시점(AuthRepositoryImpl.saveTokensAndUser)에 이미 기록돼 있다.
     */
    private suspend fun emitPostLoginNavigation() {
        if (settings.getBoolean(PENDING_SIGNUP_PAYWALL, false)) {
            _effect.emit(AuthContract.Effect.NavigateToSignUpLoading)
        } else {
            _effect.emit(AuthContract.Effect.NavigateToHome)
        }
    }

    /**
     * 연결된 로그인 수단을 서버 기준으로 다시 맞춘다.
     *
     * 서버의 해제 가드와 같은 계산(AuthService.connectedAuthMethods)이 내려오므로, 이 값을
     * 쓰는 한 화면의 판단과 서버의 판단이 어긋나지 않는다.
     *
     * 실패하면 기존 값을 그대로 둔다. 비워 버리면 "유일한 로그인 수단"으로 오판해 해제를
     * 막아 버리는데, 그건 네트워크가 잠깐 끊긴 것치고는 너무 센 결과다.
     */
    private suspend fun refreshConnectedProviders() {
        if (!_state.value.isAuthenticated) return
        authRepository.fetchConnectedProviders()
            .onSuccess { providers ->
                _state.update {
                    it.copy(connectedProviders = providers)
                }
            }
            .onFailure { Napier.w("연결된 로그인 수단 조회실패: ${it.message}") }
    }

    /**
     * 로그인 성공 직후, Play에 결제는 됐지만 서버에 검증·반영되지 않은 구매가 있는지 확인해
     * 자동으로 복구한다. 결제 도중 앱이 크래시 나거나(영수증 확인 전에 종료) acknowledge
     * 호출이 실패해도, 다음에 로그인할 때(대개 곧바로 재실행) 여기서 조용히 다시 맞춰진다 —
     * 사용자가 Paywall의 "복원" 버튼을 직접 눌러야 할 필요가 없도록 한다.
     */
    private suspend fun restorePendingPurchases() {
        val purchased = runCatching { playBillingManager.queryActivePurchases() }
            .onFailure { Napier.w("로그인 후 결제 내역 조회 실패: ${it.message}") }
            .getOrDefault(emptyList())
            .filter { it.state == BillingPurchaseState.PURCHASED }

        // 기기에 구매가 없어도 서버의 구독 상태(웹훅 반영, 다른 기기 구매, 만료)를 받아 로컬 판정을 맞춘다.
        if (purchased.isEmpty()) {
            billingRepository.getSubscriptionStatus()
                .onFailure { Napier.w("로그인 후 구독 상태 조회 실패: ${it.message}") }
            return
        }

        billingRepository.restorePurchases(purchased)
            .onFailure { Napier.w("로그인 후 결제 자동 복구 실패: ${it.message}") }
    }

    /** 가입 직후 1회용 플래그를 소비한다. 가입 로딩 화면이 페이월로 넘어갈 때 호출한다. */
    fun consumeSignUpPending() {
        settings.putBoolean(PENDING_SIGNUP_PAYWALL, false)
    }

    /** 화면 동작을 받아 순서대로 처리한다. */
    fun sendIntent(intent: AuthContract.Intent) {
        // 🐛 버그 수정: isLoading 가드가 _state.value를 읽기만 하고, 실제로 true가 되는 건
        // socialLogin()이 인텐트 채널 액터 코루틴에서 비동기로 처리되기 시작할 때였다. 연속
        // 두 번 클릭하면 둘 다 액터가 아직 첫 번째를 처리하기 전에 sendIntent를 통과해 버려
        // 가드가 무력화됐다(두 클릭 모두 로그인 시도로 이어짐). 여기서 동기적으로 바로
        // isLoading을 세워 둘째 클릭이 들어오는 틈을 없앤다.
        if (intent is AuthContract.Intent.SocialLoginClicked) {
            if (_state.value.isLoading) {
                Napier.w("이미 로그인 처리 중입니다.")
                QaLog.log(QaEvent.LOGIN_DUP_BLOCKED, "provider" to intent.provider, "reason" to "loading")
                return
            }
            // 탈퇴 계정 복구 중에는 중복 로그인을 막는다.
            if (_state.value.withdrawnAccountProvider != null) {
                Napier.w("탈퇴 계정 복구 다이얼로그가 열려 있어 로그인을 막습니다.")
                return
            }
            _state.update { it.copy(isLoading = true) }
        }
        modelScope.launch { _intentChannel.send(intent) }
    }

    /** 인텐트 하나를 처리한다. */
    private suspend fun processIntent(intent: AuthContract.Intent) = when (intent) {
        is AuthContract.Intent.SocialLoginClicked -> socialLogin(intent.provider)
        is AuthContract.Intent.SocialConnectClicked -> connectSocial(intent.provider)
        is AuthContract.Intent.DisconnectRequested -> requestDisconnect(intent.provider)
        is AuthContract.Intent.DisconnectConfirmDismissed -> _state.update { it.copy(disconnectConfirm = null) }
        is AuthContract.Intent.DisconnectErrorDismissed -> _state.update { it.copy(disconnectError = null) }
        is AuthContract.Intent.SocialDisConnectClicked -> disconnect(intent.provider)

        is AuthContract.Intent.LastAuthMethodBlockDismissed ->
            _state.update { it.copy(lastAuthMethodBlockMessage = null) }

        is AuthContract.Intent.WithdrawnAccountDismissed ->
            _state.update {
                it.copy(
                    withdrawnAccountMessage = null,
                    isWithdrawnAccountRestorable = false,
                    withdrawnAccountProvider = null,
                )
            }

        is AuthContract.Intent.WithdrawnAccountRestoreConfirmed -> {
            val provider = _state.value.withdrawnAccountProvider
            _state.update {
                it.copy(
                    withdrawnAccountMessage = null,
                    isWithdrawnAccountRestorable = false,
                    withdrawnAccountProvider = null,
                    // 🐛 버그 수정: withdrawStep이 이전 탈퇴에서 DONE으로 남아 있으면, 복구한
                    // 계정이 다음 번 탈퇴 사유 선택→"다음"을 눌렀을 때 WithdrawalConfirmDetailScreen의
                    // LaunchedEffect(withdrawStep)이 최초 컴포지션에서 바로 DONE을 보고
                    // 온보딩으로 튕겨 버렸다(이 ViewModel은 Koin 싱글톤이라 복구해도 리셋되지
                    // 않았다). 복구 시점에 다음 탈퇴 흐름을 위해 NONE으로 되돌린다.
                    withdrawStep = WithdrawStep.NONE,
                )
            }
            QaLog.log(QaEvent.WITHDRAW, "step" to "restore_confirmed", "provider" to provider)
            if (provider != null) socialLogin(provider, restore = true) else Unit
        }
        is AuthContract.Intent.WithdrawnAccountStartNewConfirmed -> {
            val provider = _state.value.withdrawnAccountProvider
            _state.update {
                it.copy(
                    withdrawnAccountMessage = null,
                    isWithdrawnAccountRestorable = false,
                    withdrawnAccountProvider = null,
                )
            }
            // 🐛 예전엔 같은 요청을 다시 보내 서버가 또 410 을 주고 같은 다이얼로그가 반복됐다.
            // 서버에 "옛 계정을 지우고 새로 가입"을 명시해 보낸다. 성공하면 isNewUser=true 라
            // 기존 가입 흐름(saveSignupFlag → 가입 축하 화면)을 그대로 탄다.
            if (provider != null) {
                QaLog.log(QaEvent.WITHDRAW, "step" to "start_new_confirmed", "provider" to provider)
                _state.update { it.copy(isLoading = true, message = null) }
                handleLoginResult(provider, authRepository.startNewAccount(provider))
            } else Unit
        }
        is AuthContract.Intent.OnboardingShown -> refreshReviewerLoginFlag()
        is AuthContract.Intent.ReviewerLoginTriggered -> openReviewerLoginIfEnabled()
        is AuthContract.Intent.ReviewerLoginDismissed -> _state.update {
            it.copy(isReviewerLoginDialogVisible = false, reviewerLoginError = null, isReviewerLoginLoading = false)
        }
        is AuthContract.Intent.ReviewerLoginSubmitted -> reviewerLogin(intent.email, intent.password)
        is AuthContract.Intent.GuestLoginClicked -> {
            modelScope.launch {
                // 토큰을 지우기 전에, 아직 서버에 못 올린 기록을 한 번 더 올려 본다(로컬 기록은 곧 지워진다).
                runCatching { sleepSessionRepository.syncPendingSessions() }
                authRepository.logout()
                clearLocalAccountData("logout")
                // 24시간 얼리버드 창을 이 기기 기준으로 연다(이미 열렸으면 서버가 처음 시각을 그대로 둔다).
                // 이 안에 소셜 가입하면 가입 계정이 같은 창을 잇는다.
                billingRepository.getEarlyBird(isGuest = true)
                    .onFailure { Napier.w("게스트 얼리버드 창 열기 실패: ${it.message}") }
            }
            _effect.emit(AuthContract.Effect.NavigateToHome)
        }
        is AuthContract.Intent.MessageShown -> _state.update { it.copy(message = null, isMessageInfo = false) }

        is AuthContract.Intent.SelectWithdrawReason -> {
            // 탈퇴 흐름의 시작. 이 ViewModel 은 Koin 싱글톤이라 예전 탈퇴의 DONE 이 남아 있으면(탈퇴 후
            // 다른 계정·게스트로 다시 들어온 경우) 확인 화면이 열리자마자 온보딩으로 튕겼다. 여기서 되돌린다.
            _state.update { it.copy(withdrawReason = intent.reason, withdrawStep = WithdrawStep.NONE) }
        }

        is AuthContract.Intent.WithdrawConfirmed -> {
            // withdraw() 의 성공/실패 결과만이 withdrawStep 을 정한다. 미리 DONE 으로
            // 바꾸면 API 가 실패해도 화면은 이미 성공으로 보고 다음 단계로 넘어간다.
            withdraw()
        }

        is AuthContract.Intent.LogoutClicked -> {
            QaLog.log(QaEvent.LOGOUT, "step" to "clicked")
            modelScope.launch {
                // 토큰을 지우기 전에, 아직 서버에 못 올린 기록을 한 번 더 올려 본다(로컬 기록은 곧 지워진다).
                runCatching { sleepSessionRepository.syncPendingSessions() }
                authRepository.logout()
                clearLocalAccountData("logout")
            }
            _effect.emit(AuthContract.Effect.NavigateToHome)
        }

        // 계정 화면은 들어올 때마다 서버에 연결 수단을 다시 묻는다. 예전에는 로그인 "전환"
        // 시점(observeAuthStatusPipeline)에서만 불러서, 다른 기기에서 수단을 연결·해제하고
        // 돌아오면 화면이 옛 상태를 그대로 보여줬다.
        is AuthContract.Intent.AccountScreenShown -> {
            refreshConnectedProviders()
            refreshSleepCalendar()
        }

        // 탈퇴 대안. 화면 이동은 Effect 로 올려 AppScreens 가 처리한다.
        is AuthContract.Intent.AlternativeGuideClicked ->
            _effect.emit(AuthContract.Effect.NavigateToSleepGuide)

        is AuthContract.Intent.AlternativePrivacyClicked ->
            _effect.emit(AuthContract.Effect.NavigateToDataReset)

        // 1:1 문의는 카카오톡 채널 채팅을 직접 띄운다(ChatViewModel.openChat 과 같은 절차).
        is AuthContract.Intent.AlternativeSupportClicked -> chatSupportManager.openChannelChat()

        is AuthContract.Intent.ResetDataClicked ->
            _state.update { it.copy(showResetDataDialog = true) }

        is AuthContract.Intent.ResetDataErrorDismissed ->
            _state.update { it.copy(resetDataError = null) }

        is AuthContract.Intent.ResetDataCancelled ->
            _state.update { it.copy(showResetDataDialog = false) }

        is AuthContract.Intent.ResetDataConfirmed -> {
            // 실패 팝업의 "다시 시도"도 이 인텐트를 보낸다 — 이전 실패 안내는 닫는다.
            _state.update { it.copy(showResetDataDialog = false, resetDataError = null) }
            resetData()
        }
    }

    /** "데이터 초기화" — 계정/로그인은 그대로 두고 저장된 수면 기록만 지운다. */
    //
    // 🐛 버그 수정
    //  - 게스트는 서버 토큰이 없어 DELETE가 늘 401로 실패했고, "서버 성공 후에만 로컬 삭제" 순서 때문에
    //    아무것도 지워지지 않았다. 게스트는 서버 백업이 없으므로 로컬만 지운다.
    //  - 실패 시 "데이터 초기화 실패 (401) : …" 같은 내부 메시지가 그대로 노출됐다. 상세는 로그로만 남긴다.
    //  - 성공해도 싱글턴 ReportViewModel/조언 캐시가 옛 기록을 계속 보여 줘 실패처럼 보였다.
    //    성공 시 조언 캐시를 지우고 DataResetCompleted로 화면이 리포트를 다시 읽게 한다.
    private suspend fun resetData() {
        val isGuest = runCatching { authRepository.getUserContext() }.getOrNull() is User.AuthInfo.Guest
        val result = if (isGuest) {
            sleepSessionRepository.deleteAllLocalSessions()
        } else {
            sleepSessionRepository.deleteAllSessions()
        }
        result
            .onSuccess {
                clearSleepAdviceCache()
                _state.update { it.copy(sleepCalendarScores = emptyMap(), localSleepRecordCount = 0) }
                _state.update { it.copy(message = getString(Res.string.account_reset_data_success), isMessageInfo = true) }
                _effect.emit(AuthContract.Effect.DataResetCompleted)
            }
            .onFailure { error ->
                Napier.e("데이터 초기화 실패: ${error.message}", error)
                // 스낵바 한 줄로는 왜 실패했는지 알 수 없었다. 원인별 문구를 팝업으로 띄운다.
                val reason = failureReasonMessage(
                    classifyFailure(error, isLocalOperation = isGuest),
                )
                _state.update { it.copy(resetDataError = reason) }
            }
    }

    /** 지금 로그인한 수단. 로그인 상태가 아니면 null. */
    private fun activeProvider(): AuthProvider? =
        (_state.value.userType as? User.AuthInfo.Member)?.provider ?: _state.value.lastUsedProvider

    /** 해제 버튼: 지금 로그인한 수단이면 강한 안내(자동 전환), 아니면 가벼운 안내를 띄운다. */
    private fun requestDisconnect(provider: AuthProvider) {
        val state = _state.value
        if (state.isDisconnecting) return
        val others = state.connectedProviders - provider
        _state.update {
            it.copy(
                disconnectConfirm = AuthContract.DisconnectConfirm(
                    provider = provider,
                    isActive = provider == activeProvider(),
                    switchTo = others.firstOrNull(),
                ),
            )
        }
    }

    /**
     * 확인 다이얼로그에서 해제를 눌렀다.
     *
     * 지금 로그인한 수단(A)을 해제하면 남은 수단(B)으로 전환한다. 같은 계정이라 토큰은 그대로지만,
     * 이 기기의 로컬 캐시는 비우고 서버 기록으로 다시 채운다. 서버에 못 올린 기록이 있는데 올릴 수 없으면
     * (오프라인) 그 기록이 사라지지 않게 해제 자체를 멈추고 안내한다.
     */
    private suspend fun disconnect(provider: AuthProvider) {
        val confirm = _state.value.disconnectConfirm
        _state.update { it.copy(disconnectConfirm = null) }
        val jwt = tokenRepository.getAccessToken()
        if (jwt == null) {
            _state.update { it.copy(message = getString(Res.string.auth_disconnect_unavailable)) }
            return
        }
        val isActive = confirm?.isActive ?: (provider == activeProvider())
        val switchTo = confirm?.switchTo ?: (_state.value.connectedProviders - provider).firstOrNull()
        _state.update { it.copy(isDisconnecting = true) }
        try {
            if (isActive && sleepSessionRepository.pendingSyncCount() > 0) {
                runCatching { sleepSessionRepository.syncPendingSessions() }
                if (sleepSessionRepository.pendingSyncCount() > 0) {
                    QaLog.log(QaEvent.SOCIAL_LINK, "action" to "unlink", "result" to "blocked_pending_sync", "provider" to provider)
                    _state.update { it.copy(message = getString(Res.string.account_disconnect_pending_sync), isMessageInfo = false) }
                    return
                }
            }
            authRepository.disconnectSocial(jwt = jwt, provider = provider)
                .onSuccess {
                    // 낙관적으로 먼저 지워 화면이 즉시 반응하게 하고, 서버 기준으로 다시 맞춘다.
                    _state.update { it.copy(connectedProviders = it.connectedProviders - provider) }
                    if (isActive && switchTo != null) switchToRemainingProvider(switchTo)
                    refreshConnectedProviders()
                    _state.update {
                        it.copy(
                            message = if (isActive && switchTo != null) {
                                getString(Res.string.account_disconnect_switched, providerLabel(switchTo))
                            } else {
                                getString(Res.string.account_disconnect_done, providerLabel(provider))
                            },
                            isMessageInfo = true,
                        )
                    }
                }
                .onFailure { error -> handleDisconnectFailure(provider, error) }
        } finally {
            _state.update { it.copy(isDisconnecting = false) }
        }
    }

    /** 남은 수단으로 전환: 현재 수단 기록 → 로컬 캐시 비우기 → 서버 기록 복원 → 화면 갱신. */
    private suspend fun switchToRemainingProvider(next: AuthProvider) {
        authRepository.switchActiveProvider(next)
        settings.putString(LAST_USED_PROVIDER, next.name)
        _state.update { state ->
            state.copy(
                lastUsedProvider = next,
                userType = (state.userType as? User.AuthInfo.Member)?.copy(provider = next) ?: state.userType,
            )
        }
        clearLocalAccountData("provider_switch")
        sleepSessionRepository.restoreFromServer()
            .onFailure { Napier.w("전환 후 서버 기록 복원 실패: ${it.message}") }
        refreshSleepCalendar()
        _effect.emit(AuthContract.Effect.DataResetCompleted)
    }

    private suspend fun handleDisconnectFailure(provider: AuthProvider, error: Throwable) {
        if (error is LastAuthMethodError) {
            QaLog.log(QaEvent.SOCIAL_LINK, "action" to "unlink", "result" to "blocked_last_method", "provider" to provider)
            _state.update { it.copy(lastAuthMethodBlockMessage = error.message) }
            return
        }
        readOnlyMessageOrNull(error)?.let { msg ->
            _state.update { it.copy(message = msg, isMessageInfo = false) }
            return
        }
        val kind = when {
            // 서버: "연결되지 않은 로그인 수단" → 이미 해제된 상태다. 목록을 서버 기준으로 다시 맞춘다.
            error is ApiHttpException && error.status == 400 -> AuthContract.DisconnectError.ALREADY_DISCONNECTED
            classifyFailure(error) == FailureReason.NETWORK -> AuthContract.DisconnectError.NETWORK
            else -> AuthContract.DisconnectError.GENERIC
        }
        if (kind == AuthContract.DisconnectError.ALREADY_DISCONNECTED) refreshConnectedProviders()
        _state.update { it.copy(disconnectError = kind) }
    }

    private suspend fun providerLabel(provider: AuthProvider): String = getString(
        when (provider) {
            AuthProvider.KAKAO -> Res.string.auth_provider_kakao
            AuthProvider.GOOGLE -> Res.string.auth_provider_google
        }
    )

    /** 로컬 기록 수와 최근 1년 달력 데이터를 가져온다. */
    @OptIn(kotlin.time.ExperimentalTime::class)
    private fun refreshSleepCalendar() {
        modelScope.launch {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            val sessions = runCatching {
                sleepSessionRepository
                    .getSessionByDateRange(LocalDate(1900, 1, 1), today)
            }.getOrElse {
                Napier.w("측정 기록 달력 조회 실패: ${it.message}")
                emptyList()
            }
            val calendarStart = today.minus(DatePeriod(days = CALENDAR_LOOKBACK_DAYS))
            // 같은 날 기록이 여럿이면 리포트 달력처럼 가장 긴 기록의 점수를 쓴다.
            val scores = sessions.filter { it.date >= calendarStart }
                .longestPerDay()
                .associate { it.date to it.sleepScore }
            val recordCount = sessions.asSequence().map { it.date }.distinct().count()
            _state.update {
                it.copy(
                    sleepCalendarScores = scores,
                    localSleepRecordCount = recordCount,
                )
            }
        }
    }

    /**
     * 로그아웃·탈퇴 뒤 이 기기에 남은 계정 데이터(수면 기록, 조언 캐시)를 지운다.
     *
     * 예전에는 토큰과 사용자 캐시만 지워서, 같은 기기로 다른 계정이 로그인하면 이전 계정의
     * 수면 기록과 조언이 새 계정 화면에 섞여 보였다. 서버에 올라간 기록은 다시 로그인하면 restoreFromServer 로 내려받는다.
     */
    private suspend fun clearLocalAccountData(reason: String) {
        sleepSessionRepository.deleteAllLocalSessions()
            .onFailure { Napier.w("[$reason] 로컬 수면 기록 삭제 실패: ${it.message}") }
        clearSleepAdviceCache()
        _state.update { it.copy(sleepCalendarScores = emptyMap(), localSleepRecordCount = 0) }
        QaLog.log(QaEvent.DATA_CLEARED, "reason" to reason, "cleared" to "localSleepSessions,sleepAdviceCache")
    }

    private fun clearSleepAdviceCache() {
        runCatching {
            // 예전 조언 캐시도 함께 지운다 — 남겨 두면 지운 밤의 흔적이 남는다.
            settings.keys.filter { it.startsWith("sleep_advice_") }
                .forEach(settings::remove)
        }
    }

    /** 소셜 토큰을 받아 로그인한다. 탈퇴 계정이면 복구 안내를, 신규 가입이면 가입 화면 이동을 낸다. */
    private suspend fun socialLogin(provider: AuthProvider, restore: Boolean = false) {
        Napier.d("socialLogin 시작: $provider (restore=$restore)")
        QaLog.log(QaEvent.LOGIN, "step" to "start", "provider" to provider, "restore" to restore)
        _state.update {
            it.copy(isLoading = true, message = null, withdrawnAccountMessage = null)
        }

        val loginResult = when (provider) {
            AuthProvider.GOOGLE -> authRepository.loginWithGoogle(restore)
            AuthProvider.KAKAO -> authRepository.loginWithKakao(restore)
        }
        handleLoginResult(provider, loginResult)
    }

    /** 로그인 응답의 성공/실패 처리. 소셜 버튼과 기기 계정 가입이 같은 경로를 쓴다. */
    private suspend fun handleLoginResult(
        provider: AuthProvider,
        result: Result<AuthInfoResponse>,
    ) {
        result
            .onSuccess {
                Napier.d("소셜 로그인 성공 응답 완료: $provider")
                _state.update {
                    it.copy(isLoading = false)
                }
            }
            .onFailure { error ->
                Napier.e("소셜 로그인 최종 실패 ($provider): ${error.message}", error)
                val cancelled = (error as? SocialAuthException)?.cancelled == true ||
                    error.message?.contains("Cancelled", ignoreCase = true) == true
                if (cancelled) {
                    QaLog.log(QaEvent.SOCIAL_CANCEL, "provider" to provider, "flow" to "login")
                }
                QaLog.log(
                    QaEvent.LOGIN, "step" to "final", "result" to if (cancelled) "cancelled" else "fail",
                    "provider" to provider, "error" to error::class.simpleName,
                    "withdrawn" to (error.findWithdrawnAccountError() != null),
                )
                // 탈퇴한 계정은 일반 실패와 다르게 다룬다. 유예 기간이 남았으면 복구할지
                // 물어야 하고, 지났으면 다시 가입하라고 안내해야 한다.
                //
                // 서버 메시지 문자열을 그대로 보여주지 않는다 — 로케일도 못 바꾸고,
                // "복구"라는 글자가 포함돼 있는지로 복구 가능 여부를 추론하는 건 우연에
                // 기댄 것이다. 구조화된 isRestorable/restorableUntil로 앱이 직접 문구를 짠다.
                val withdrawn = error.findWithdrawnAccountError()
                if (withdrawn != null) {
                    handleWithdrawnAccountError(provider, withdrawn)
                    return@onFailure
                }
                // 예외 메시지(서버 본문·SDK 영어 문구)를 그대로 보여주지 않는다 — 원인별 안내 문구를 고른다.
                val userMessage = when (classifyFailure(error)) {
                    FailureReason.NETWORK -> getString(Res.string.error_reason_network)
                    FailureReason.SERVER -> getString(Res.string.error_reason_server)
                    else -> getString(Res.string.auth_login_failed)
                }
                _state.update { it.copy(isLoading = false, message = userMessage) }
            }
    }

    /**
     * 소셜 로그인은 Result 를 여러 겹으로 감싸 돌려주므로(저장소의 runCatching 안에서
     * getOrThrow) 원인을 cause 사슬까지 따라가며 찾아야 한다.
     */
    private fun Throwable.findWithdrawnAccountError(): WithdrawnAccountError? {
        var current: Throwable? = this
        while (current != null) {
            if (current is WithdrawnAccountError) return current
            current = current.cause
        }
        return null
    }

    /** 로그인한 계정에 다른 소셜 수단을 연결하고 연결 목록을 새로 받는다. */
    private fun connectSocial(provider: AuthProvider) {
        modelScope.launch {
            _state.update { it.copy(isLoading = true, withdrawnAccountMessage = null) }
            socialAuthService.getSocialToken(provider)
                .onSuccess { socialToken ->
                    val jwt = tokenRepository.getAccessToken() ?: run {
                        // 토큰이 없으면 isLoading이 영원히 true로 남던 문제 수정
                        _state.update { it.copy(isLoading = false, message = getString(Res.string.auth_social_failed)) }
                        return@onSuccess
                    }
                    authRepository.connectSocial(provider, jwt, socialToken)
                        .onSuccess {
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    connectedProviders = it.connectedProviders + provider
                                )
                            }
                            refreshConnectedProviders()
                        }
                        .onFailure { error ->
                            val withdrawn = error.findWithdrawnAccountError()
                            if (withdrawn != null) {
                                handleWithdrawnAccountError(provider, withdrawn)
                                return@onFailure
                            }
                            val msg = readOnlyMessageOrNull(error)
                                ?: if (classifyFailure(error) == FailureReason.NETWORK) getString(Res.string.error_reason_network)
                                else getString(Res.string.auth_connect_failed)
                            _state.update { it.copy(isLoading = false, message = msg, isMessageInfo = false) }
                            Napier.e("소셜 연결 실패: ${error.message}")
                        }
                }
                .onFailure { error ->
                    val cancelled = (error as? SocialAuthException)?.cancelled == true
                    if (cancelled) QaLog.log(QaEvent.SOCIAL_CANCEL, "provider" to provider, "flow" to "link")
                    QaLog.log(
                        QaEvent.SOCIAL_LINK, "action" to "link", "step" to "social_token",
                        "result" to if (cancelled) "cancelled" else "fail", "provider" to provider,
                    )
                    val message = when {
                        cancelled -> null
                        error is SocialAuthException -> error.message
                        else -> getString(Res.string.auth_social_failed)
                    }
                    _state.update { it.copy(isLoading = false, message = message) }
                    Napier.e("소셜 토큰 획득 실패: ${error.message}")
                }
        }
    }

    /** 탈퇴 계정 로그인(410)을 서버가 알려 준 구간에 맞는 안내 상태로 바꾼다. */
    private suspend fun handleWithdrawnAccountError(provider: AuthProvider, withdrawn: WithdrawnAccountError) {
        // 410 본문을 못 읽으면 어느 구간인지 모른다. 🐛 예전엔 이때 "새로운 계정으로 시작"으로 떨어져
        // 30일이 안 된 계정에도 새 가입 다이얼로그가 떴다. 일반 안내만 띄운다.
        if (!withdrawn.bodyParsed) {
            _state.update {
                it.copy(isLoading = false, message = getString(Res.string.auth_withdrawn_unknown))
            }
            return
        }
        val type = when (withdrawn.status?.uppercase()) {
            "BLOCKED" -> WithdrawnAccountType.WITHIN_7_DAYS
            "RESTORABLE" -> WithdrawnAccountType.BETWEEN_8_AND_30_DAYS
            "EXPIRED" -> WithdrawnAccountType.AFTER_30_DAYS
            // 예전 서버(status 없음): 복구 가능 여부와 재가입 시각으로 짐작한다.
            else -> when {
                withdrawn.isRestorable -> WithdrawnAccountType.BETWEEN_8_AND_30_DAYS
                withdrawn.restorableUntil != null -> WithdrawnAccountType.WITHIN_7_DAYS
                else -> WithdrawnAccountType.AFTER_30_DAYS
            }
        }
        val isRestorable = type == WithdrawnAccountType.BETWEEN_8_AND_30_DAYS
        val rejoinDateTime = withdrawn.restorableUntil
            ?.takeIf { type == WithdrawnAccountType.WITHIN_7_DAYS }
            ?.let(::parseServerDateTime)

        val message = when (type) {
            WithdrawnAccountType.WITHIN_7_DAYS -> getString(
                Res.string.auth_withdrawn_body_7days,
                rejoinDateTime?.let {
                    "${it.year}년 ${it.month.number}월 ${it.day}일 " +
                        "${it.hour.toString().padStart(2, '0')}:" +
                        it.minute.toString().padStart(2, '0')
                } ?: "탈퇴 후 7일"
            )
            WithdrawnAccountType.BETWEEN_8_AND_30_DAYS -> getString(Res.string.auth_withdrawn_body_8_30days)
            WithdrawnAccountType.AFTER_30_DAYS -> getString(Res.string.auth_withdrawn_body_after_30days)
        }

        _state.update {
            it.copy(
                isLoading = false,
                withdrawnAccountMessage = message,
                isWithdrawnAccountRestorable = isRestorable,
                withdrawnAccountType = type,
                withdrawnAccountProvider = provider,
            )
        }
    }

    /**
     * 서버 시각을 이 기기 시간대의 시각으로 읽는다. 새 서버는 오프셋을 붙여(…+09:00) 보내므로 정확히
     * 바꾸고, 오프셋이 없는 예전 값은 그대로 읽는다.
     */
    @OptIn(kotlin.time.ExperimentalTime::class)
    private fun parseServerDateTime(iso: String): LocalDateTime? =
        runCatching { kotlin.time.Instant.parse(iso).toLocalDateTime(TimeZone.currentSystemDefault()) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(iso) }.getOrNull()

    /** 회원 탈퇴를 요청하고 결과를 withdrawStep(DONE/FAILED)으로 알린다. */
    private suspend fun withdraw() {
        QaLog.log(QaEvent.WITHDRAW, "step" to "request", "hasReason" to (_state.value.withdrawReason != null))
        _state.update { it.copy(isLoading = true) }
        // 🐛 버그 수정: authRepository.withdraw()는 이미 Result<Unit>을 돌려주는데, 이걸
        // 또 runCatching { }으로 감싸면 "바깥쪽 runCatching이 캐치하는 건 예외뿐이라,
        // withdraw()가 예외를 던지지 않고 Result.failure를 정상적으로 리턴만 해도 바깥쪽은
        // 항상 성공"이 되어 .onFailure가 사실상 죽은 코드였다. 즉 서버가 탈퇴를 거부해도
        // 화면은 항상 "탈퇴 완료"로 넘어갔다. authRepository.withdraw()가 돌려주는 Result를
        // 그대로 쓴다.
        authRepository.withdraw()
            .onSuccess {
                clearLocalAccountData("withdraw")
                QaLog.log(QaEvent.WITHDRAW, "step" to "done")
                _state.update {
                    it.copy(
                        isLoading = false,
                        withdrawStep = WithdrawStep.DONE,
                        isAuthenticated = false
                    )
                }
            }
            .onFailure { error ->
                // 실패를 NONE이 아니라 FAILED로 남겨야 로딩 화면이 완료 화면으로 넘어가지 않는다.
                QaLog.log(QaEvent.WITHDRAW, "step" to "failed", "error" to error::class.simpleName)
                _state.update {
                    it.copy(
                        isLoading = false,
                        withdrawStep = WithdrawStep.FAILED,
                        message = error.message ?: getString(Res.string.auth_withdraw_failed)
                    )
                }
            }
    }

    /** 심사관 로그인을 열지 서버에 묻는다. 로그인한 상태면 묻지 않는다. 실패하면 닫힌 쪽으로 둔다. */
    private suspend fun refreshReviewerLoginFlag() {
        if (_state.value.isAuthenticated) return
        val enabled = fetchReviewerLoginEnabled()
        _state.update { it.copy(isReviewerLoginEnabled = enabled) }
    }

    /** 탭 감지 시점에 서버 설정을 다시 확인해, 설정 조회 전의 빠른 탭도 놓치지 않는다. */
    private suspend fun openReviewerLoginIfEnabled() {
        if (_state.value.isAuthenticated) return
        val enabled = fetchReviewerLoginEnabled()
        _state.update { state ->
            val canOpen = enabled && !state.isAuthenticated
            state.copy(
                isReviewerLoginEnabled = enabled,
                isReviewerLoginDialogVisible = canOpen,
                reviewerLoginError = if (canOpen) null else state.reviewerLoginError,
            )
        }
    }

    /**
     * 스토어 심사관 전용 로그인. 성공하면 소셜 로그인과 같은 경로(observeAuthStatusPipeline)로 홈에 간다.
     * 실패 문구는 원인을 자세히 나누지 않는다(이메일이 맞는지 따로 알려 주지 않는다).
     */
    private suspend fun reviewerLogin(email: String, password: String) {
        if (_state.value.isReviewerLoginLoading) return
        if (email.isBlank() || password.isEmpty()) {
            _state.update { it.copy(reviewerLoginError = getString(Res.string.reviewer_login_failed)) }
            return
        }
        _state.update { it.copy(isReviewerLoginLoading = true, reviewerLoginError = null) }
        authRepository.reviewerLogin(email, password)
            .onSuccess {
                _state.update {
                    it.copy(isReviewerLoginLoading = false, isReviewerLoginDialogVisible = false, reviewerLoginError = null)
                }
            }
            .onFailure { error ->
                val message = when {
                    error is ApiHttpException && error.status == 429 -> getString(Res.string.reviewer_login_too_many)
                    error is ApiHttpException && (error.status == 401 || error.status == 404) ->
                        getString(Res.string.reviewer_login_failed)
                    else -> failureReasonMessage(classifyFailure(error))
                }
                _state.update { it.copy(isReviewerLoginLoading = false, reviewerLoginError = message) }
            }
    }

    /** 심사관 계정이 막힌 쓰기 기능을 불렀으면 안내 문구를, 아니면 null 을 돌려준다. */
    private suspend fun readOnlyMessageOrNull(error: Throwable): String? =
        if (classifyFailure(error) == FailureReason.READ_ONLY) getString(Res.string.reviewer_read_only) else null

    /** 실패 원인별 안내 문구. 원인을 모르면 [fallback]을 쓴다. */
    private suspend fun failureReasonMessage(reason: FailureReason): String =
        getString(
            when (reason) {
                FailureReason.NETWORK -> Res.string.error_reason_network
                FailureReason.UNAUTHORIZED -> Res.string.error_reason_unauthorized
                FailureReason.SERVER -> Res.string.error_reason_server
                FailureReason.LOCAL -> Res.string.error_reason_local
                FailureReason.READ_ONLY -> Res.string.reviewer_read_only
                FailureReason.UNKNOWN -> Res.string.error_reason_unknown
            }
        )
}
/** 연속 측정 일수를 셀 때 거슬러 볼 최대 기간(일). */
private const val CALENDAR_LOOKBACK_DAYS = 365
