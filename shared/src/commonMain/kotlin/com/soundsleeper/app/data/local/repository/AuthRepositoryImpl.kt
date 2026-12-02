package com.soundsleeper.app.data.local.repository

import com.soundsleeper.app.data.auth.AuthStatusResolver
import com.soundsleeper.app.data.auth.UserCacheManager
import com.soundsleeper.app.data.local.dao.UserDao
import com.soundsleeper.app.data.local.mapper.toUserDomain
import com.soundsleeper.app.data.preferences.AppPreferencesManager
import com.soundsleeper.app.data.remote.api.AuthApi
import com.soundsleeper.app.data.remote.dto.request.SocialConnectRequest
import com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse
import com.soundsleeper.app.data.remote.mapper.responseToUser
import com.soundsleeper.app.data.auth.SessionManager
import com.soundsleeper.app.domain.model.AuthStatus
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.domain.repository.AuthRepository
import com.soundsleeper.app.domain.repository.TokenRepository
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.platform.AnalyticsEvent
import com.soundsleeper.app.platform.AnalyticsTracker
import com.soundsleeper.app.platform.NoOpAnalyticsTracker
import com.soundsleeper.app.platform.PurchaseIdentityManager
import com.soundsleeper.app.platform.SocialAuthManager
import io.github.aakira.napier.Napier
import io.ktor.client.statement.HttpResponse
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** [AuthRepository] 구현. 서버 API·소셜 SDK·토큰 저장소·사용자 캐시를 묶는다. */
class AuthRepositoryImpl(
    private val authApi: AuthApi,
    private val tokenRepository: TokenRepository,
    private val userDao: UserDao,
    private val socialAuthManager: SocialAuthManager,
    private val authStatusResolver: AuthStatusResolver,
    private val userCacheManager: UserCacheManager,
    private val sessionManager: SessionManager,
    private val appPreferencesManager: AppPreferencesManager,
    private val purchaseIdentityManager: PurchaseIdentityManager,
    private val analytics: AnalyticsTracker = NoOpAnalyticsTracker,
) : AuthRepository {

    override suspend fun getUserContext(): User.AuthInfo {
        if (!tokenRepository.isSessionAlive()) {
            return User.AuthInfo.Guest
        }

        val provider = appPreferencesManager.getProvider() ?: return User.AuthInfo.Guest
        val user = userDao.getUser() ?: return User.AuthInfo.Guest

        return User.AuthInfo.Member(
            memberEmail = user.email,
            authId = user.userId.toString(),
            provider = provider
        )
    }

    override fun observeAuthStatus(): Flow<AuthStatus> = combine(
        userDao.observeUser(),
        tokenRepository.observeAccessToken(),
        tokenRepository.isLoggedIn()
    ) { userEntity, accessToken, _ ->
        val provider = appPreferencesManager.getProvider()
        val validAccessToken = accessToken ?: tokenRepository.getAccessToken() ?: ""
        val hasRefreshToken = tokenRepository.isRefreshTokenAvailable()
        val isAccessTokenValid = tokenRepository.isAccessTokenValid()
        authStatusResolver.resolve(
            userEntity = userEntity,
            provider = provider,
            accessToken = validAccessToken,
            hasRefreshToken = hasRefreshToken,
            isAccessTokenValid = isAccessTokenValid,
        )
    }
    // 복구(restore=true) 재시도 때 SDK 로그인 창을 다시 띄우지 않도록 직전 소셜 토큰을 provider 별로 둔다.
    // 예전에는 한 칸을 구글·카카오가 같이 써서, 카카오로 시도한 뒤 구글 복구를 누르면 카카오 토큰이 나갔다.
    private val lastSocialTokens = mutableMapOf<AuthProvider, String>()

    override suspend fun socialLogin(
        provider: AuthProvider,
        accessToken: String,
        restore: Boolean,
    ): Result<AuthInfoResponse> = run {
        Napier.d("[AUTH02-01] 소셜 로그인 요청 시작: provider=$provider, restore=$restore")
        QaLog.log(QaEvent.LOGIN, "step" to "server_request", "provider" to provider, "restore" to restore)
        authApi.socialLogin(provider, accessToken, restore)
            .onSuccess { authInfo ->
                QaLog.log(
                    QaEvent.LOGIN, "step" to "result", "result" to "ok", "provider" to provider,
                    "userId" to authInfo.user.userId, "newUser" to authInfo.isNewUser, "restore" to restore,
                )
                appPreferencesManager.saveProvider(provider)
                saveAuthInfo(authInfo)
                analytics.setUserId(authInfo.user.userId.toString())
                analytics.track(
                    AnalyticsEvent.Login(method = provider.name.lowercase(), isNewUser = authInfo.isNewUser)
                )
                if (authInfo.isNewUser) {
                    Napier.i("[AUTH02-03] 신규 회원 가입 및 서버 회원 생성 성공: userId=${authInfo.user.userId}")
                } else {
                    Napier.i("[AUTH02-02] 기존 계정 로그인 성공: userId=${authInfo.user.userId}")
                }
                Napier.d("[AUTH02-06] 로그인 토큰 검증 및 저장 완료")
            }
            .onFailure {
                Napier.e("[AUTH08-02] 소셜 로그인 실패: provider=$provider, error=${it.message}")
                QaLog.log(
                    QaEvent.LOGIN, "step" to "result", "result" to "fail", "provider" to provider,
                    "error" to it::class.simpleName,
                )
            }
    }

    override suspend fun loginWithGoogle(restore: Boolean): Result<AuthInfoResponse> = runCatching {
        val idToken = lastSocialTokens[AuthProvider.GOOGLE]?.takeIf { restore && it.isNotBlank() }
            ?: (socialAuthManager.getGoogleToken() ?: throw Exception("Google Login Cancelled"))
        lastSocialTokens[AuthProvider.GOOGLE] = idToken
        socialLogin(AuthProvider.GOOGLE, idToken, restore).getOrThrow()
    }

    override suspend fun loginWithKakao(restore: Boolean): Result<AuthInfoResponse> = runCatching {
        val token = lastSocialTokens[AuthProvider.KAKAO]?.takeIf { restore && it.isNotBlank() }
            ?: (socialAuthManager.getKakaoToken() ?: throw Exception("카카오 토큰을 획득하지 못했습니다. (응답 Null)"))
        lastSocialTokens[AuthProvider.KAKAO] = token
        socialLogin(AuthProvider.KAKAO, token, restore).getOrThrow()
    }

    override suspend fun connectSocial(provider: AuthProvider, jwt: String, socialToken: String): Result<Unit> =
        authApi.connectSocial(SocialConnectRequest(provider, socialToken)).also {
            Napier.d("[AUTH10-01] 소셜 계정 연동 요청 완료: provider=$provider")
            QaLog.log(
                QaEvent.SOCIAL_LINK, "action" to "link", "provider" to provider,
                "result" to if (it.isSuccess) "ok" else "fail",
                "error" to it.exceptionOrNull()?.let { e -> e::class.simpleName },
            )
        }

    override suspend fun refreshToken(refreshToken: String): Result<AuthInfoResponse> =
        authApi.refreshToken(refreshToken)
            .onSuccess { response ->
                Napier.d("[AUTH05-03] Refresh Token을 통한 Access Token 자동 갱신 성공")
                tokenRepository.saveAccessToken(response.accessToken)
                tokenRepository.saveRefreshToken(response.refreshToken)
            }
            .onFailure {
                Napier.w("[AUTH06-01] Refresh Token 만료 또는 유효하지 않음: ${it.message}")
            }

    override suspend fun logout(): Result<Unit> = runCatching {
        Napier.d("[AUTH04-02] 로그아웃 실행 시작")
        authApi.logout().onSuccess {
            Napier.d("[AUTH04-04 & AUTH04-05] Access Token 삭제 및 Refresh Token 서버 폐기 완료")
            QaLog.log(QaEvent.LOGOUT, "step" to "server", "result" to "ok")
        }.onFailure {
            Napier.w("[AUTH04] authApi.logout failed: ${it.message}, continuing local cleanup")
            QaLog.log(QaEvent.LOGOUT, "step" to "server", "result" to "fail", "error" to it::class.simpleName)
        }
        socialAuthManager.logout()
        sessionManager.clearSession()
        userCacheManager.clearUser()
        purchaseIdentityManager.reset()
        analytics.setUserId(null)
        logLocalDataCleared("logout")
        Napier.d("[AUTH04-02] 로그아웃 완료 및 로그인 화면 전환 준비")
    }

    /**
     * 로그아웃·탈퇴 때 이 저장소가 지우는 범위를 남긴다. 로컬 수면 기록과 조언 캐시는
     * AuthViewModel.clearLocalAccountData 가 이어서 지운다. ActiveSessionStore(측정 중 세션)는 남긴다.
     */
    private fun logLocalDataCleared(reason: String) {
        QaLog.log(QaEvent.SESSION_CLEARED, "reason" to reason, "accessCleared" to true, "refreshCleared" to true)
        QaLog.log(
            QaEvent.DATA_CLEARED, "reason" to reason,
            "cleared" to "tokens,provider,userCache,purchaseIdentity,analyticsUserId",
            "kept" to "activeSession",
        )
    }

    override suspend fun withdraw(reason: String?): Result<Unit> =
        authApi.withdraw(reason).onSuccess {
            Napier.d("[AUTH11-04] 회원 탈퇴 완료 및 로컬 데이터 정리")
            QaLog.log(QaEvent.WITHDRAW, "step" to "server", "result" to "ok")
            socialAuthManager.logout()
            sessionManager.clearSession()
            userCacheManager.clearUser()
            purchaseIdentityManager.reset()
            analytics.setUserId(null)
            logLocalDataCleared("withdraw")
        }.onFailure {
            QaLog.log(QaEvent.WITHDRAW, "step" to "server", "result" to "fail", "error" to it::class.simpleName)
        }

    override suspend fun getUser(): User? = userDao.getUser()?.toUserDomain()

    override suspend fun updateNickname(nickname: String): Result<User> =
        authApi.updateNickname(nickname).map { response ->
            response.responseToUser().also { userCacheManager.saveUser(it) }
        }

    override suspend fun fetchConnectedProviders(): Result<Set<AuthProvider>> =
        authApi.getUserInfo().map { it.connectedProviders }.also {
            QaLog.log(
                QaEvent.SOCIAL_LINK, "action" to "list",
                "providers" to it.getOrNull()?.sorted(), "result" to if (it.isSuccess) "ok" else "fail",
            )
        }

    override suspend fun disconnectSocial(jwt: String, provider: AuthProvider): Result<HttpResponse> =
        authApi.disconnectSocial(provider).also {
            QaLog.log(
                QaEvent.SOCIAL_LINK, "action" to "unlink", "provider" to provider,
                "result" to if (it.isSuccess) "ok" else "fail",
                "error" to it.exceptionOrNull()?.let { e -> e::class.simpleName },
            )
        }

    override suspend fun resetLocalUserData(): Result<Unit> = runCatching {
        appPreferencesManager.resetLocalUserData()
    }
    /** 로그인 응답을 저장한다: 가입 직후 표시, 사용자 캐시, 결제 SDK 식별, 토큰. */
    private suspend fun saveAuthInfo(authInfoResponse: AuthInfoResponse) {
        saveSignupFlag(authInfoResponse)

        val user = authInfoResponse.user.responseToUser()

        userCacheManager.saveUser(user)
        purchaseIdentityManager.identify(user.userId.toString())
        sessionManager.saveTokens(
            accessToken = authInfoResponse.accessToken,
            refreshToken = authInfoResponse.refreshToken
        )
    }
    /** 이번 로그인이 신규 가입이면 가입 직후 페이월을 띄우도록 표시해 둔다. */
    private fun saveSignupFlag(
        authInfoResponse: AuthInfoResponse
    ) {
        appPreferencesManager.saveSignupFlag(authInfoResponse.isNewUser)
    }
}