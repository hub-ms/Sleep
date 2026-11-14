
package com.soundsleeper.app.ui.auth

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
import kotlin.time.Clock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.math.ceil
import com.soundsleeper.app.platform.CrashReporter
import com.soundsleeper.app.platform.SocialAuthService
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.auth_disconnect_failed
import com.soundsleeper.app.resources.auth_disconnect_unavailable
import com.soundsleeper.app.resources.auth_login_failed
import com.soundsleeper.app.resources.auth_reset_data_failed
import com.soundsleeper.app.resources.account_reset_data_success
import com.soundsleeper.app.resources.auth_re_registration_forbidden
import com.soundsleeper.app.resources.auth_session_expired
import com.soundsleeper.app.resources.auth_withdraw_failed
import com.soundsleeper.app.resources.auth_withdrawn_account_fallback
import com.soundsleeper.app.resources.auth_withdrawn_grace_message
import com.soundsleeper.app.resources.auth_withdrawn_restore_prompt
import com.soundsleeper.app.ui.common.AppScopedScreenModel
import com.soundsleeper.app.util.PreferencesKeys.App.PENDING_SIGNUP_PAYWALL
import io.github.aakira.napier.Napier
import org.jetbrains.compose.resources.getString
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
) : AppScopedScreenModel() {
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
    private fun observeAuthStatusPipeline() {
        authRepository.observeAuthStatus()
            .onEach { authStatus ->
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
                        if (!wasAuthenticated) {
                            refreshConnectedProviders()
                            restorePendingPurchases()
                            emitPostLoginNavigation()
                        }
                    }

                    is AuthStatus.NotLoggedIn, AuthStatus.LoggedOut, AuthStatus.FirstLaunch -> {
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

    fun sendIntent(intent: AuthContract.Intent) {
        if (_state.value.isLoading && intent is AuthContract.Intent.SocialLoginClicked) {
            Napier.w("이미 로그인 처리 중입니다.")
            return
        }
        // 탈퇴 계정 복구 중에는 중복 로그인을 막는다.
        if (_state.value.withdrawnAccountProvider != null && intent is AuthContract.Intent.SocialLoginClicked) {
            Napier.w("탈퇴 계정 복구 다이얼로그가 열려 있어 로그인을 막습니다.")
            return
        }
        modelScope.launch { _intentChannel.send(intent) }
    }

    private suspend fun processIntent(intent: AuthContract.Intent) = when (intent) {
        is AuthContract.Intent.SocialLoginClicked -> socialLogin(intent.provider)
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
                            _state.update { it.copy(lastAuthMethodBlockMessage = error.message) }
                        } else {
                            val fallback = getString(Res.string.auth_disconnect_failed)
                            _state.update { it.copy(message = error.message ?: fallback) }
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
                )
            }
            if (provider != null) socialLogin(provider, restore = true) else Unit
        }
        is AuthContract.Intent.GuestLoginClicked -> {
            modelScope.launch {
                authRepository.logout()
            }
            _effect.emit(AuthContract.Effect.NavigateToHome)
        }
        is AuthContract.Intent.UpdateNickname -> {
            _state.update { it.copy(user = it.user?.copy(nickname = intent.nickname)) }
        }
        is AuthContract.Intent.MessageShown -> _state.update { it.copy(message = null) }

        is AuthContract.Intent.WithdrawClicked -> {
            _state.update { it.copy(withdrawStep = WithdrawStep.WARNING) }
        }

        is AuthContract.Intent.SelectWithdrawReason -> {
            _state.update { it.copy(withdrawReason = intent.reason) }
        }

        is AuthContract.Intent.WithdrawConfirmed -> {
            // withdraw() 의 성공/실패 결과만이 withdrawStep 을 정한다. 미리 DONE 으로
            // 바꾸면 API 가 실패해도 화면은 이미 성공으로 보고 다음 단계로 넘어간다.
            withdraw()
        }

        is AuthContract.Intent.WithdrawCancelled -> {
            _state.update { it.copy(withdrawStep = WithdrawStep.NONE) }
        }
        is AuthContract.Intent.LogoutClicked -> {
            modelScope.launch {
                authRepository.logout()
            }
            _effect.emit(AuthContract.Effect.NavigateToHome)
        }

        is AuthContract.Intent.LogoutConfirmed -> {
            modelScope.launch {
                authRepository.logout()
            }
        }

        is AuthContract.Intent.LogoutCancelled -> {}

        // 계정 화면은 들어올 때마다 서버에 연결 수단을 다시 묻는다. 예전에는 로그인 "전환"
        // 시점(observeAuthStatusPipeline)에서만 불러서, 다른 기기에서 수단을 연결·해제하고
        // 돌아오면 화면이 옛 상태를 그대로 보여줬다.
        is AuthContract.Intent.AccountScreenShown -> refreshConnectedProviders()

        // 탈퇴 대안. 화면 이동은 Effect 로 올려 AppScreens 가 처리한다.
        is AuthContract.Intent.AlternativeTipClicked ->
            _effect.emit(AuthContract.Effect.NavigateToSleepGuide)

        is AuthContract.Intent.AlternativeGuideClicked ->
            _effect.emit(AuthContract.Effect.NavigateToSleepGuide)

        is AuthContract.Intent.AlternativePrivacyClicked ->
            _effect.emit(AuthContract.Effect.NavigateToDataReset)

        // 1:1 문의는 카카오톡 채널 채팅을 직접 띄운다(ChatViewModel.openChat 과 같은 절차).
        is AuthContract.Intent.AlternativeSupportClicked -> chatSupportManager.openChannelChat()

        is AuthContract.Intent.ResetDataClicked ->
            _state.update { it.copy(showResetDataDialog = true) }

        is AuthContract.Intent.ResetDataCancelled ->
            _state.update { it.copy(showResetDataDialog = false) }

        is AuthContract.Intent.ResetDataConfirmed -> {
            _state.update { it.copy(showResetDataDialog = false) }
            resetData()
        }
    }

    /** "데이터 초기화" — 계정/로그인은 그대로 두고 저장된 수면 기록만 지운다. */
    private suspend fun resetData() {
        sleepSessionRepository.deleteAllSessions()
            .onSuccess {
                _state.update { it.copy(message = getString(Res.string.account_reset_data_success)) }
            }
            .onFailure { error ->
                val fallback = getString(Res.string.auth_reset_data_failed)
                _state.update { it.copy(message = error.message ?: fallback) }
            }
    }

    private suspend fun socialLogin(provider: AuthProvider, restore: Boolean = false) {
        Napier.d("socialLogin 시작: $provider (restore=$restore)")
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
                val fallback = getString(Res.string.auth_login_failed)
                _state.update {
                    it.copy(
                        isLoading = false,
                        message = error.message ?: fallback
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
     * [isoLocalDateTime](서버의 `LocalDateTime`, 타임존 정보 없음)까지 남은 날짜 수를
     * 올림으로 계산한다. 서버가 UTC로 도는 동안 기기가 다른 타임존이면 하루 정도
     * 어긋날 수 있지만, 유예기간 안내 문구에는 그 정도 오차가 치명적이지 않다.
     */
    private fun daysUntil(isoLocalDateTime: String): Int = runCatching {
        val target = LocalDateTime.parse(isoLocalDateTime).toInstant(TimeZone.currentSystemDefault())
        val remaining = target - Clock.System.now()
        ceil(remaining.inWholeHours / 24.0).toInt()
    }.getOrDefault(0)

    private fun connectSocial(provider: AuthProvider) {
        modelScope.launch {
            _state.update { it.copy(isLoading = true, withdrawnAccountMessage = null) }
            socialAuthService.getSocialToken(provider)
                .onSuccess { socialToken ->
                    val jwt = tokenRepository.getAccessToken() ?: return@onSuccess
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
                    _state.update { it.copy(isLoading = false, message = error.message) }
                    Napier.e("소셜 토큰 획득 실패: ${error.message}")
                }
        }
    }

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

    private suspend fun withdraw() {
        _state.update { it.copy(isLoading = true) }
        runCatching { authRepository.withdraw() }
            .onSuccess {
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
                val fallback = getString(Res.string.auth_withdraw_failed)
                _state.update {
                    it.copy(
                        isLoading = false,
                        withdrawStep = WithdrawStep.FAILED,
                        message = error.message ?: fallback
                    )
                }
            }
    }
}