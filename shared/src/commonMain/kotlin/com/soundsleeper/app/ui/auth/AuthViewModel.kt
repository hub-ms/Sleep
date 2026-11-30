
package com.soundsleeper.app.ui.auth

import com.soundsleeper.app.resources.reviewer_login_disabled
import com.soundsleeper.app.resources.reviewer_login_invalid
import com.soundsleeper.app.data.remote.api.ReviewerLoginRejectedError
import com.soundsleeper.app.util.FailureReason
import com.soundsleeper.app.util.classifyFailure
import org.jetbrains.compose.resources.StringResource
import com.soundsleeper.app.resources.error_reason_network
import com.soundsleeper.app.resources.error_reason_unauthorized
import com.soundsleeper.app.resources.error_reason_server
import com.soundsleeper.app.resources.error_reason_local
import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.data.remote.api.LastAuthMethodError
import com.soundsleeper.app.data.remote.api.WithdrawnAccountError
import com.soundsleeper.app.domain.model.AuthStatus
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.domain.model.BillingPurchaseState
import com.soundsleeper.app.domain.repository.AuthRepository
import com.soundsleeper.app.domain.repository.BillingRepository
import com.soundsleeper.app.domain.repository.SleepSessionRepository
import com.soundsleeper.app.domain.repository.TokenRepository
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse
import com.soundsleeper.app.platform.ChatSupportManager
import com.soundsleeper.app.platform.PlayBillingManager
import com.soundsleeper.app.platform.CrashReporter
import com.soundsleeper.app.platform.SocialAuthException
import com.soundsleeper.app.platform.SocialAuthService
import com.soundsleeper.app.resources.account_nickname_updated
import com.soundsleeper.app.resources.account_nickname_update_failed
import com.soundsleeper.app.data.remote.api.NicknameRejectedError
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.auth_disconnect_failed
import com.soundsleeper.app.resources.auth_disconnect_unavailable
import com.soundsleeper.app.resources.auth_login_failed
import com.soundsleeper.app.resources.auth_reset_data_failed
import com.soundsleeper.app.resources.auth_social_failed
import com.soundsleeper.app.resources.account_reset_data_success
import com.soundsleeper.app.resources.auth_re_registration_forbidden
import com.soundsleeper.app.resources.auth_session_expired
import com.soundsleeper.app.resources.auth_withdraw_failed
import com.soundsleeper.app.resources.auth_withdrawn_restore_prompt
import com.soundsleeper.app.ui.common.AppScopedScreenModel
import com.soundsleeper.app.domain.streak.SleepStreakCalculator
import com.soundsleeper.app.domain.insight.NoiseShieldStore
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import com.soundsleeper.app.util.PreferencesKeys.App.PENDING_SIGNUP_PAYWALL
import io.github.aakira.napier.Napier
import org.jetbrains.compose.resources.getString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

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
    scope: CoroutineScope? = null,
) : AppScopedScreenModel(scope) {
    private val _state = MutableStateFlow(AuthContract.State())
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
                                userType = User.AuthInfo.Member(
                                    memberEmail = authStatus.user.email.orEmpty(),
                                    authId = authStatus.user.userId.toString(),
                                    provider = authStatus.provider
                                )
                            )
                        }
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

        if (purchased.isEmpty()) return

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
        is AuthContract.Intent.ReviewerLoginSubmitted -> reviewerLogin(intent.email, intent.password)
        is AuthContract.Intent.SocialConnectClicked -> connectSocial(intent.provider)
        is AuthContract.Intent.SocialDisConnectClicked -> {
            val jwt = tokenRepository.getAccessToken()
            if (jwt != null) {
                authRepository.disconnectSocial(jwt = jwt, provider = intent.provider)
                    .onSuccess {
                        // 낙관적으로 먼저 지워 화면이 즉시 반응하게 하고, 서버 기준으로 다시 맞춘다.
                        _state.update { it.copy(connectedProviders = it.connectedProviders - intent.provider) }
                        refreshConnectedProviders()
                    }.onFailure { error ->
                        // 마지막 수단 차단(409)은 일반 실패와 달리 차단 안내로 보여준다.
                        if (error is LastAuthMethodError) {
                            QaLog.log(QaEvent.SOCIAL_LINK, "action" to "unlink", "result" to "blocked_last_method", "provider" to intent.provider)
                            _state.update { it.copy(lastAuthMethodBlockMessage = error.message) }
                        } else {
                            // 🐛 성능/정확성: error.message가 있으면 쓸 일이 없는데도 fallback을
                            // 매번 미리 계산했다. ?: 의 지연 평가를 살려 필요할 때만 조회한다.
                            _state.update { it.copy(message = error.message ?: getString(Res.string.auth_disconnect_failed)) }
                        }
                    }
            } else {
                _state.update { it.copy(message = getString(Res.string.auth_disconnect_unavailable)) }
            }
        }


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
        is AuthContract.Intent.GuestLoginClicked -> {
            modelScope.launch {
                // 토큰을 지우기 전에, 아직 서버에 못 올린 기록을 한 번 더 올려 본다(로컬 기록은 곧 지워진다).
                runCatching { sleepSessionRepository.syncPendingSessions() }
                authRepository.logout()
                clearLocalAccountData("logout")
            }
            _effect.emit(AuthContract.Effect.NavigateToHome)
        }
        is AuthContract.Intent.UpdateNickname -> updateNickname(intent.nickname)
        is AuthContract.Intent.NicknameErrorCleared -> _state.update { it.copy(nicknameError = null) }
        is AuthContract.Intent.MessageShown -> _state.update { it.copy(message = null) }

        is AuthContract.Intent.SelectWithdrawReason -> {
            _state.update { it.copy(withdrawReason = intent.reason) }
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
            refreshSleepStreak()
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
                _state.update { it.copy(sleepStreakDays = 0) }
                _state.update { it.copy(message = getString(Res.string.account_reset_data_success)) }
                _effect.emit(AuthContract.Effect.DataResetCompleted)
            }
            .onFailure { error ->
                Napier.e("데이터 초기화 실패: ${error.message}", error)
                // 스낵바 한 줄로는 왜 실패했는지 알 수 없었다. 원인별 문구를 팝업으로 띄운다.
                val reason = failureReasonMessage(
                    classifyFailure(error, isLocalOperation = isGuest),
                    fallback = Res.string.auth_reset_data_failed,
                )
                _state.update { it.copy(resetDataError = reason) }
            }
    }

    /** 최근 1년 기록으로 연속 측정 일수를 다시 센다. 실패해도 화면에는 0으로 남는다. */
    @OptIn(kotlin.time.ExperimentalTime::class)
    private fun refreshSleepStreak() {
        modelScope.launch {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            val sessions = runCatching {
                sleepSessionRepository
                    .getSessionByDateRange(today.minus(DatePeriod(days = STREAK_LOOKBACK_DAYS)), today)
            }.getOrElse {
                Napier.w("연속 측정 일수 계산 실패: ${it.message}")
                emptyList()
            }
            val streak = SleepStreakCalculator.calculate(sessions.map { it.date }, today)
            // 같은 날 기록이 여럿이면 리포트 달력처럼 마지막(최신) 기록의 점수를 쓴다.
            val scores = sessions.associate { it.date to it.sleepEfficiency }
            _state.update { it.copy(sleepStreakDays = streak, sleepCalendarScores = scores) }
        }
    }

    /**
     * 로그아웃·탈퇴 뒤 이 기기에 남은 계정 데이터(수면 기록, 조언 캐시)를 지운다.
     *
     * 예전에는 토큰과 사용자 캐시만 지워서, 같은 기기로 다른 계정이 로그인하면 이전 계정의
     * 수면 기록과 조언이 새 계정 화면에 섞여 보였다. 서버에 올라간 기록은 다시 로그인하면 내려받는다.
     */
    private suspend fun clearLocalAccountData(reason: String) {
        sleepSessionRepository.deleteAllLocalSessions()
            .onFailure { Napier.w("[$reason] 로컬 수면 기록 삭제 실패: ${it.message}") }
        clearSleepAdviceCache()
        _state.update { it.copy(sleepStreakDays = 0) }
        QaLog.log(QaEvent.DATA_CLEARED, "reason" to reason, "cleared" to "localSleepSessions,sleepAdviceCache")
    }

    private fun clearSleepAdviceCache() {
        runCatching {
            // 조언 캐시와 소음 방어 실드 기록(세션별)도 함께 지운다 — 남겨 두면 지운 밤의 흔적이 남는다.
            settings.keys.filter { it.startsWith("sleep_advice_") || it.startsWith(NoiseShieldStore.PREFIX) }
                .forEach(settings::remove)
        }
    }

    /**
     * 스토어 심사 계정 로그인(가입 화면 3탭).
     *
     * 성공하면 인증 상태 파이프라인이 가입 로딩 → 페이월 이동을 흘린다(저장소가 신규 가입 플래그를 세운다).
     * 실패 문구는 가입 화면 스낵바(message)로 보여 준다.
     */
    private suspend fun reviewerLogin(email: String, password: String) {
        if (_state.value.isLoading) return
        _state.update { it.copy(isLoading = true, message = null) }
        QaLog.log(QaEvent.LOGIN, "step" to "start", "provider" to "reviewer")
        authRepository.loginAsReviewer(email, password)
            .onFailure { error ->
                val res = when ((error as? ReviewerLoginRejectedError)?.disabled) {
                    false -> Res.string.reviewer_login_invalid
                    true -> Res.string.reviewer_login_disabled
                    null -> Res.string.auth_login_failed
                }
                QaLog.log(QaEvent.LOGIN, "step" to "final", "result" to "fail", "provider" to "reviewer",
                    "error" to error::class.simpleName)
                _state.update { it.copy(isLoading = false, message = getString(res)) }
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
                _state.update {
                    it.copy(
                        isLoading = false,
                        message = error.message ?: getString(Res.string.auth_login_failed)
                    )
                }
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

    /**
     * 서버에 닉네임 변경을 요청한다. 성공하면 로컬 캐시가 갱신되며 [observeAuthStatus] 파이프라인이
     * state.user를 새 닉네임으로 바꾸고, 안내 문구(snackbar)를 띄운다. 거절되면 서버 문구를
     * [AuthContract.State.nicknameError]에 담아 편집 대화상자가 그대로 보여준다.
     */
    private fun updateNickname(nickname: String) {
        if (_state.value.isUpdatingNickname) return
        modelScope.launch {
            _state.update { it.copy(isUpdatingNickname = true, nicknameError = null) }
            authRepository.updateNickname(nickname)
                .onSuccess { user ->
                    _state.update {
                        it.copy(
                            user = user,
                            isUpdatingNickname = false,
                            message = getString(Res.string.account_nickname_updated),
                        )
                    }
                }
                .onFailure { error ->
                    // 서버가 거절한 경우(중복·30일 제한·길이)는 서버 문구가 곧 이유다. 그 밖에는
                    // 연결·로그인 만료·서버 오류를 나눠 안내한다.
                    val reason = (error as? NicknameRejectedError)?.message?.takeIf { it.isNotBlank() }
                        ?: failureReasonMessage(
                            classifyFailure(error),
                            fallback = Res.string.account_nickname_update_failed,
                        )
                    _state.update { it.copy(isUpdatingNickname = false, nicknameError = reason) }
                }
        }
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
                            _state.update { it.copy(isLoading = false, message = error.message) }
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

    /** 탈퇴 계정 로그인(410)을 복구 가능 여부에 맞는 안내 상태로 바꾼다. */
    private suspend fun handleWithdrawnAccountError(provider: AuthProvider, withdrawn: WithdrawnAccountError) {
        val isRestorable = withdrawn.isRestorable
        val message = if (isRestorable) {
            getString(Res.string.auth_withdrawn_restore_prompt)
        } else {
            getString(Res.string.auth_re_registration_forbidden)
        }
        _state.update {
            it.copy(
                isLoading = false,
                withdrawnAccountMessage = message,
                isWithdrawnAccountRestorable = isRestorable,
                withdrawnAccountProvider = provider,
            )
        }
    }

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

    /** 실패 원인별 안내 문구. 원인을 모르면 [fallback]을 쓴다. */
    private suspend fun failureReasonMessage(reason: FailureReason, fallback: StringResource): String =
        getString(
            when (reason) {
                FailureReason.NETWORK -> Res.string.error_reason_network
                FailureReason.UNAUTHORIZED -> Res.string.error_reason_unauthorized
                FailureReason.SERVER -> Res.string.error_reason_server
                FailureReason.LOCAL -> Res.string.error_reason_local
                FailureReason.UNKNOWN -> fallback
            }
        )
}
/** 연속 측정 일수를 셀 때 거슬러 볼 최대 기간(일). */
private const val STREAK_LOOKBACK_DAYS = 365
