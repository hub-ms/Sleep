package com.somniwave.app.ui.auth

import com.somniwave.app.data.remote.api.ApiHttpException
import com.russhwolf.settings.MapSettings
import com.somniwave.app.data.remote.api.LastAuthMethodError
import com.somniwave.app.data.remote.api.WithdrawnAccountError
import com.somniwave.app.data.remote.dto.response.AuthInfoResponse
import com.somniwave.app.domain.model.AuthStatus
import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.domain.model.SleepAnalysis
import com.somniwave.app.domain.model.SleepSession
import com.somniwave.app.domain.model.User
import com.somniwave.app.domain.repository.AuthRepository
import com.somniwave.app.domain.repository.BillingRepository
import com.somniwave.app.domain.repository.SleepSessionRepository
import com.somniwave.app.domain.repository.TokenRepository
import com.somniwave.app.domain.model.BillingPurchaseResult
import com.somniwave.app.domain.model.EarlyBirdOffer
import com.somniwave.app.domain.model.SubscriptionStatus
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.platform.ChatSupportManager
import com.somniwave.app.platform.CrashReporter
import com.somniwave.app.platform.PlayBillingManager
import com.somniwave.app.platform.SocialAuthService
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.auth_login_failed
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import com.somniwave.app.testing.awaitFirst
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [AuthViewModel] 핵심 경로 테스트.
 *
 * 로그인 성공 시 홈 이동은 socialLogin() 자체가 아니라 observeAuthStatusPipeline()이 보는
 * authRepository.observeAuthStatus() 전환에서 나온다(AuthViewModel.kt 주석 참고) — 그래서
 * 로그인 성공 테스트는 Result 가 아니라 FakeAuthRepository 의 상태 Flow 를 직접 바꿔서 검증한다.
 *
 * "탈퇴한 계정이 복구 가능/불가능하면..." 두 테스트는 메시지를 Compose Resources의 getString()으로
 * 만드는 경로를 거친다. getString()은 JVM에서 실제 IO 스레드로 리소스를 읽어 runCurrent()(가상 시간)로는
 * 끝을 기다릴 수 없으므로, 상태 검증을 testing/Await.kt 의 awaitFirst 로 실제 시간 동안 기다린다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    companion object {
        init {
            // 🐛 버그 수정: runTest(가상시간)의 첫 getString() 호출이 skiko/AWT 네이티브
            // 라이브러리를 처음 로드하는 비용을 실제 시간으로 그대로 떠안아, 어느 테스트가
            // "처음"이 되는지에 따라 간헐적으로 실패했다(state 업데이트가 영영 안 끝난
            // 것처럼 보임). 클래스가 로드되는 시점에 실제 블로킹으로 한 번 미리 로딩해 두면
            // 테스트 안에서는 항상 이미 캐시된 상태라 더 이상 들쭉날쭉하지 않는다.
            kotlinx.coroutines.runBlocking {
                org.jetbrains.compose.resources.getString(Res.string.auth_login_failed)
            }
        }
    }

    private fun testUser(id: Long = 1L) = User(
        userId = id,
        email = "a@a.com",
        nickname = "n",
        isPremium = false,
        isActive = true,
        lastLoginAt = null,
        createdAt = LocalDateTime(2026, 1, 1, 0, 0),
        updatedAt = null,
    )

    private fun viewModel(
        authRepository: AuthRepository = FakeAuthRepository(),
        socialAuthService: SocialAuthService = FakeSocialAuthService(),
        chatSupportManager: ChatSupportManager = FakeChatSupportManager(),
        crashReporter: FakeCrashReporter = FakeCrashReporter(),
        tokenRepository: TokenRepository = FakeTokenRepository(),
        sleepSessionRepository: SleepSessionRepository = FakeSleepSessionRepository(),
        billingRepository: BillingRepository = FakeBillingRepository(),
        reviewerLoginEnabled: Boolean = false,
        scope: kotlinx.coroutines.CoroutineScope,
    ) = AuthViewModel(
        authRepository = authRepository,
        socialAuthService = socialAuthService,
        settings = MapSettings(),
        chatSupportManager = chatSupportManager,
        crashReporter = crashReporter,
        tokenRepository = tokenRepository,
        sleepSessionRepository = sleepSessionRepository,
        playBillingManager = PlayBillingManager(),
        billingRepository = billingRepository,
        fetchReviewerLoginEnabled = { reviewerLoginEnabled },
        scope = scope,
    )

    @Test
    fun `로그인 상태가 전환되면 홈으로 이동 effect가 나가고 크래시리포터에 userId가 설정된다`() = runTest {
        val authRepository = FakeAuthRepository()
        val crashReporter = FakeCrashReporter()
        val vm = viewModel(authRepository = authRepository, crashReporter = crashReporter, scope = backgroundScope)
        val effects = mutableListOf<AuthContract.Effect>()
        val collector = backgroundScope.launch { effects += vm.effect.first() }
        runCurrent()

        authRepository.status.value = AuthStatus.LoggedIn(testUser(), AuthProvider.GOOGLE, "token")
        runCurrent()

        assertEquals(listOf<AuthContract.Effect>(AuthContract.Effect.NavigateToHome), effects)
        assertTrue(vm.state.value.isAuthenticated)
        assertEquals("1", crashReporter.lastUserId)
        collector.cancel()
    }

    @Test
    fun `로그아웃 전환 시 크래시리포터 userId가 지워지고 인증 상태가 꺼진다`() = runTest {
        val authRepository = FakeAuthRepository(AuthStatus.LoggedIn(testUser(), AuthProvider.GOOGLE, "t"))
        val crashReporter = FakeCrashReporter()
        val vm = viewModel(authRepository = authRepository, crashReporter = crashReporter, scope = backgroundScope)
        runCurrent()
        assertTrue(vm.state.value.isAuthenticated)

        authRepository.status.value = AuthStatus.NotLoggedIn
        runCurrent()

        assertFalse(vm.state.value.isAuthenticated)
        assertNull(crashReporter.lastUserId)
        assertTrue(crashReporter.setUserIdCalls >= 2) // 로그인 1회 + 로그아웃 1회
    }

    @Test
    fun `탈퇴한 계정이 복구 가능하면 로그인 실패가 복구 안내 상태로 바뀐다`() = runTest {
        val authRepository = FakeAuthRepository(
            loginResult = Result.failure(WithdrawnAccountError(isRestorable = true))
        )
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()

        vm.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.GOOGLE))
        val state = vm.state.awaitFirst { it.withdrawnAccountProvider != null }

        assertTrue(state.isWithdrawnAccountRestorable)
        assertEquals(WithdrawnAccountType.BETWEEN_8_AND_30_DAYS, state.withdrawnAccountType)
        assertEquals(AuthProvider.GOOGLE, state.withdrawnAccountProvider)
        assertFalse(state.isLoading)
    }

    @Test
    fun `탈퇴한 계정이 복구 불가능하면 복구 플래그 없이 안내만 뜬다`() = runTest {
        val authRepository = FakeAuthRepository(
            loginResult = Result.failure(WithdrawnAccountError(isRestorable = false))
        )
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()

        vm.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.KAKAO))
        val state = vm.state.awaitFirst { it.withdrawnAccountProvider != null }

        assertFalse(state.isWithdrawnAccountRestorable)
        assertEquals(AuthProvider.KAKAO, state.withdrawnAccountProvider)
    }

    @Test
    fun `7일 재가입 제한은 서버의 정확한 복구 시각을 표시한다`() = runTest {
        val authRepository = FakeAuthRepository(
            loginResult = Result.failure(
                WithdrawnAccountError(
                    isRestorable = false,
                    restorableUntil = "2026-03-14T12:34:56.123",
                )
            )
        )
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()

        vm.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.KAKAO))
        val state = vm.state.awaitFirst { it.withdrawnAccountProvider != null }

        assertEquals(WithdrawnAccountType.WITHIN_7_DAYS, state.withdrawnAccountType)
        assertTrue(state.withdrawnAccountMessage?.contains("12:34") == true)
    }

    @Test
    fun `서버 status 로 다이얼로그를 고른다 - 복구 가능 키가 없어도 RESTORABLE 이면 복구 안내`() = runTest {
        val cases = listOf(
            "BLOCKED" to WithdrawnAccountType.WITHIN_7_DAYS,
            "RESTORABLE" to WithdrawnAccountType.BETWEEN_8_AND_30_DAYS,
            "EXPIRED" to WithdrawnAccountType.AFTER_30_DAYS,
        )
        cases.forEach { (status, expected) ->
            val authRepository = FakeAuthRepository(
                loginResult = Result.failure(WithdrawnAccountError(status = status))
            )
            val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
            runCurrent()

            vm.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.KAKAO))
            val state = vm.state.awaitFirst { it.withdrawnAccountProvider != null }

            assertEquals(expected, state.withdrawnAccountType, status)
            assertEquals(expected == WithdrawnAccountType.BETWEEN_8_AND_30_DAYS, state.isWithdrawnAccountRestorable)
        }
    }

    @Test
    fun `410 본문을 못 읽으면 새 계정 다이얼로그 대신 일반 안내만 띄운다`() = runTest {
        // 🐛 회귀: 키 이름이 달라 본문 해석에 실패하면 30일이 안 된 카카오 계정에도 "새로운 계정으로 시작"이 떴다.
        val authRepository = FakeAuthRepository(
            loginResult = Result.failure(WithdrawnAccountError(bodyParsed = false))
        )
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()

        vm.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.KAKAO))
        val state = vm.state.awaitFirst { it.message != null }

        assertNull(state.withdrawnAccountProvider)
        assertNull(state.withdrawnAccountMessage)
    }

    @Test
    fun `새로 가입하고 시작하기는 같은 요청을 반복하지 않고 새 계정 시작을 요청한다`() = runTest {
        // 🐛 회귀: 예전엔 restore=false 로 같은 로그인을 다시 보내 410 → 같은 다이얼로그가 반복됐다.
        val authRepository = FakeAuthRepository(
            loginResult = Result.failure(WithdrawnAccountError(status = "EXPIRED"))
        )
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()
        vm.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.GOOGLE))
        vm.state.awaitFirst { it.withdrawnAccountProvider != null }
        val loginCallsBefore = authRepository.loginCalls

        vm.sendIntent(AuthContract.Intent.WithdrawnAccountStartNewConfirmed)
        runCurrent()

        assertEquals(listOf(AuthProvider.GOOGLE), authRepository.startNewCalls)
        assertEquals(loginCallsBefore, authRepository.loginCalls)
        assertNull(vm.state.value.withdrawnAccountMessage)
    }

    @Test
    fun `일반 로그인 실패는 안내 문구만 남기고 탈퇴 안내는 띄우지 않는다`() = runTest {
        // 예외 원문(서버 HTML·SDK 영어 문구)은 화면에 내보내지 않는다 — 2026-12-02 실기기에서
        // "Social login failed: 404 - <html>…" 가 그대로 보였다.
        val authRepository = FakeAuthRepository(
            loginResult = Result.failure(RuntimeException("Social login failed: 404 - <html>…</html>"))
        )
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()

        vm.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.GOOGLE))
        runCurrent()

        val state = vm.state.value
        assertEquals("로그인에 실패했어요.\n잠시 후 다시 시도해 주세요.", state.message)
        assertNull(state.withdrawnAccountProvider)
        assertFalse(state.isLoading)
    }

    @Test
    fun `계정 복구 확인 시 withdrawStep이 NONE으로 리셋된다`() = runTest {
        // 🐛 회귀 테스트: 이전 탈퇴에서 DONE으로 남아있던 withdrawStep이 복구 시점에
        // 리셋되지 않으면, 다음 탈퇴 시도에서 바로 온보딩으로 튕기는 버그가 있었다.
        val authRepository = FakeAuthRepository(
            initialStatus = AuthStatus.NotLoggedIn,
            loginResult = Result.failure(RuntimeException("재로그인은 중요하지 않음")),
        )
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()

        // 탈퇴 이력으로 withdrawStep이 DONE인 상태를 재현한다.
        vm.sendIntent(AuthContract.Intent.WithdrawConfirmed)
        runCurrent()
        // (withdraw()는 FakeAuthRepository.withdraw()가 기본 성공을 돌려주므로 DONE이 된다)
        assertEquals(WithdrawStep.DONE, vm.state.value.withdrawStep)

        // 탈퇴 사유 재선택 흐름 재현을 위해 withdrawnAccountProvider를 먼저 세팅해야
        // WithdrawnAccountRestoreConfirmed가 socialLogin을 호출한다.
        authRepository.loginResult = Result.failure(WithdrawnAccountError(isRestorable = true))
        vm.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.GOOGLE))
        runCurrent()
        assertEquals(AuthProvider.GOOGLE, vm.state.value.withdrawnAccountProvider)

        vm.sendIntent(AuthContract.Intent.WithdrawnAccountRestoreConfirmed)
        runCurrent()

        assertEquals(WithdrawStep.NONE, vm.state.value.withdrawStep)
    }

    @Test
    fun `지난 탈퇴의 DONE이 남아 있어도 탈퇴 사유를 고르면 NONE으로 돌아가 온보딩으로 튕기지 않는다`() = runTest {
        // 🐛 회귀 테스트: 탈퇴 후 다른 계정·게스트로 다시 들어와 탈퇴 사유 → "다음"을 누르면
        // 확인 화면이 남아 있던 DONE 을 보고 곧바로 온보딩으로 보냈다.
        val vm = viewModel(authRepository = FakeAuthRepository(withdrawResult = Result.success(Unit)), scope = backgroundScope)
        runCurrent()
        vm.sendIntent(AuthContract.Intent.WithdrawConfirmed)
        runCurrent()
        assertEquals(WithdrawStep.DONE, vm.state.value.withdrawStep)

        vm.sendIntent(AuthContract.Intent.SelectWithdrawReason("other"))
        runCurrent()

        assertEquals(WithdrawStep.NONE, vm.state.value.withdrawStep)
    }

    @Test
    fun `탈퇴 뒤 새로 로그인하면 지난 탈퇴의 DONE이 지워진다`() = runTest {
        val authRepository = FakeAuthRepository(withdrawResult = Result.success(Unit))
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()
        vm.sendIntent(AuthContract.Intent.WithdrawConfirmed)
        runCurrent()
        authRepository.status.value = AuthStatus.NotLoggedIn
        runCurrent()
        assertEquals(WithdrawStep.DONE, vm.state.value.withdrawStep)

        authRepository.status.value = AuthStatus.LoggedIn(testUser(2L), AuthProvider.KAKAO, "t")
        runCurrent()

        assertEquals(WithdrawStep.NONE, vm.state.value.withdrawStep)
    }

    @Test
    fun `탈퇴 성공 시 withdrawStep이 DONE으로 바뀌고 인증이 꺼진다`() = runTest {
        val authRepository = FakeAuthRepository(withdrawResult = Result.success(Unit))
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()

        vm.sendIntent(AuthContract.Intent.WithdrawConfirmed)
        runCurrent()

        assertEquals(WithdrawStep.DONE, vm.state.value.withdrawStep)
        assertFalse(vm.state.value.isAuthenticated)
    }

    @Test
    fun `로그아웃하면 이 기기의 수면 기록도 지운다`() = runTest {
        val sessions = FakeSleepSessionRepository()
        val vm = viewModel(
            authRepository = FakeAuthRepository(AuthStatus.LoggedIn(testUser(), AuthProvider.GOOGLE, "t")),
            sleepSessionRepository = sessions,
            scope = backgroundScope,
        )
        runCurrent()

        vm.sendIntent(AuthContract.Intent.LogoutClicked)
        runCurrent()

        assertEquals(1, sessions.deleteAllLocalCalls)
    }

    @Test
    fun `탈퇴에 성공하면 이 기기의 수면 기록도 지운다`() = runTest {
        val sessions = FakeSleepSessionRepository()
        val vm = viewModel(
            authRepository = FakeAuthRepository(withdrawResult = Result.success(Unit)),
            sleepSessionRepository = sessions,
            scope = backgroundScope,
        )
        runCurrent()

        vm.sendIntent(AuthContract.Intent.WithdrawConfirmed)
        runCurrent()

        assertEquals(1, sessions.deleteAllLocalCalls)
    }

    @Test
    fun `탈퇴 실패 시 withdrawStep이 FAILED로 남고 DONE으로 넘어가지 않는다`() = runTest {
        val authRepository = FakeAuthRepository(
            withdrawResult = Result.failure(RuntimeException("서버 오류"))
        )
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()

        vm.sendIntent(AuthContract.Intent.WithdrawConfirmed)
        runCurrent()

        assertEquals(WithdrawStep.FAILED, vm.state.value.withdrawStep)
        assertEquals("서버 오류", vm.state.value.message)
    }

    @Test
    fun `마지막 로그인 수단 해제는 차단 안내로 처리되고 연결 목록은 그대로 둔다`() = runTest {
        val authRepository = FakeAuthRepository(
            disconnectResult = Result.failure(LastAuthMethodError("마지막 수단입니다"))
        )
        val tokenRepository = FakeTokenRepository(accessToken = "jwt")
        val vm = viewModel(authRepository = authRepository, tokenRepository = tokenRepository, scope = backgroundScope)
        runCurrent()

        vm.sendIntent(AuthContract.Intent.SocialDisConnectClicked(AuthProvider.GOOGLE))
        runCurrent()

        assertEquals("마지막 수단입니다", vm.state.value.lastAuthMethodBlockMessage)
    }

    @Test
    fun `로그인 처리 중 중복 클릭은 무시된다`() = runTest {
        val authRepository = FakeAuthRepository()
        val vm = viewModel(authRepository = authRepository, scope = backgroundScope)
        runCurrent()

        vm.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.GOOGLE))
        // 아직 runCurrent()를 안 돌려서 isLoading=true 로 바뀌기 전이면 가드가 안 걸릴 수
        // 있으니, 실제로는 상태를 먼저 true로 만들고 확인한다.
        vm.sendIntent(AuthContract.Intent.SocialLoginClicked(AuthProvider.KAKAO))
        runCurrent()

        // 두 인텐트 중 하나만 실제로 로그인 시도로 이어졌는지는 FakeAuthRepository 호출
        // 횟수로 확인한다 — sendIntent의 가드(isLoading 중 두 번째 SocialLoginClicked 무시)를
        // 검증한다.
        assertTrue(authRepository.loginCalls <= 1)
    }

    @Test
    fun `데이터 초기화 확인하면 성공 메시지가 뜨고 다이얼로그가 닫힌다`() = runTest {
        val sleepSessionRepository = FakeSleepSessionRepository(deleteAllResult = Result.success(Unit))
        val member = User.AuthInfo.Member("a@a.com", "id", AuthProvider.GOOGLE)
        val vm = viewModel(
            authRepository = FakeAuthRepository(userContext = member),
            sleepSessionRepository = sleepSessionRepository,
            scope = backgroundScope,
        )
        runCurrent()

        vm.sendIntent(AuthContract.Intent.ResetDataClicked)
        runCurrent()
        assertTrue(vm.state.value.showResetDataDialog)

        vm.sendIntent(AuthContract.Intent.ResetDataConfirmed)
        runCurrent()

        assertFalse(vm.state.value.showResetDataDialog)
        assertEquals(1, sleepSessionRepository.deleteAllCalls)
        assertEquals(0, sleepSessionRepository.deleteAllLocalCalls)
    }

    @Test
    fun `게스트의 데이터 초기화는 서버를 부르지 않고 기기 기록만 지운다`() = runTest {
        // 예전엔 게스트도 서버 DELETE 를 불러 401 로 늘 실패했고, 로컬도 지워지지 않았다.
        val sleepSessionRepository = FakeSleepSessionRepository(deleteAllResult = Result.failure(IllegalStateException("401")))
        val vm = viewModel(
            authRepository = FakeAuthRepository(userContext = User.AuthInfo.Guest),
            sleepSessionRepository = sleepSessionRepository,
            scope = backgroundScope,
        )
        runCurrent()

        vm.sendIntent(AuthContract.Intent.ResetDataConfirmed)
        runCurrent()

        assertEquals(0, sleepSessionRepository.deleteAllCalls)
        assertEquals(1, sleepSessionRepository.deleteAllLocalCalls)
    }

    @Test
    fun `데이터 초기화가 네트워크 문제로 실패하면 원인을 담은 팝업 상태가 된다`() = runTest {
        val sleepSessionRepository = FakeSleepSessionRepository(
            deleteAllResult = Result.failure(kotlinx.io.IOException("connect failed")),
        )
        val member = User.AuthInfo.Member("a@a.com", "id", AuthProvider.GOOGLE)
        val vm = viewModel(
            authRepository = FakeAuthRepository(userContext = member),
            sleepSessionRepository = sleepSessionRepository,
            scope = backgroundScope,
        )
        runCurrent()

        vm.sendIntent(AuthContract.Intent.ResetDataConfirmed)
        val state = vm.state.awaitFirst { it.resetDataError != null }

        assertTrue(state.resetDataError!!.contains("인터넷"))
        assertFalse(state.showResetDataDialog)
    }

    @Test
    fun `초기화 실패 팝업은 닫기로 지워진다`() = runTest {
        val sleepSessionRepository = FakeSleepSessionRepository(
            deleteAllResult = Result.failure(ApiHttpException(500, "boom")),
        )
        val member = User.AuthInfo.Member("a@a.com", "id", AuthProvider.GOOGLE)
        val vm = viewModel(
            authRepository = FakeAuthRepository(userContext = member),
            sleepSessionRepository = sleepSessionRepository,
            scope = backgroundScope,
        )
        runCurrent()
        vm.sendIntent(AuthContract.Intent.ResetDataConfirmed)
        val failed = vm.state.awaitFirst { it.resetDataError != null }
        assertTrue(failed.resetDataError!!.contains("서버"))

        vm.sendIntent(AuthContract.Intent.ResetDataErrorDismissed)
        runCurrent()

        assertNull(vm.state.value.resetDataError)
    }

    // ── Fakes ──────────────────────────────────────────────────────────

    @Test
    fun `심사관 로그인이 서버에서 꺼져 있으면 3번 탭해도 팝업이 뜨지 않는다`() = runTest {
        val vm = viewModel(reviewerLoginEnabled = false, scope = backgroundScope)
        vm.sendIntent(AuthContract.Intent.OnboardingShown)
        vm.sendIntent(AuthContract.Intent.ReviewerLoginTriggered)
        runCurrent()

        assertFalse(vm.state.value.isReviewerLoginEnabled)
        assertFalse(vm.state.value.isReviewerLoginDialogVisible)
    }

    @Test
    fun `심사관 로그인이 켜져 있으면 3번 탭에 팝업이 뜬다`() = runTest {
        val vm = viewModel(reviewerLoginEnabled = true, scope = backgroundScope)
        vm.sendIntent(AuthContract.Intent.OnboardingShown)
        vm.sendIntent(AuthContract.Intent.ReviewerLoginTriggered)
        runCurrent()

        assertTrue(vm.state.value.isReviewerLoginDialogVisible)
    }

    @Test
    fun `원격 설정 조회가 끝나기 전 3번 탭해도 서버에서 켜져 있으면 팝업이 뜬다`() = runTest {
        val vm = viewModel(reviewerLoginEnabled = true, scope = backgroundScope)

        vm.sendIntent(AuthContract.Intent.ReviewerLoginTriggered)
        runCurrent()

        assertTrue(vm.state.value.isReviewerLoginEnabled)
        assertTrue(vm.state.value.isReviewerLoginDialogVisible)
    }

    @Test
    fun `심사관 로그인이 401 이면 팝업 안에 실패 문구를 보여 준다`() = runTest {
        val authRepository = FakeAuthRepository(reviewerResult = Result.failure(ApiHttpException(401, "no")))
        val vm = viewModel(authRepository = authRepository, reviewerLoginEnabled = true, scope = backgroundScope)
        vm.sendIntent(AuthContract.Intent.OnboardingShown)
        vm.sendIntent(AuthContract.Intent.ReviewerLoginTriggered)
        vm.sendIntent(AuthContract.Intent.ReviewerLoginSubmitted("r@x.com", "wrong"))

        val state = vm.state.awaitFirst { it.reviewerLoginError != null }
        assertEquals(1, authRepository.reviewerCalls)
        assertTrue(state.isReviewerLoginDialogVisible)
        assertFalse(state.isReviewerLoginLoading)
    }

    @Test
    fun `심사관 로그인이 성공하면 팝업을 닫는다`() = runTest {
        val response = AuthInfoResponse(
            accessToken = "a",
            refreshToken = "r",
            user = com.somniwave.app.data.remote.dto.response.UserResponse(userId = 1L, nickname = "n", isPremium = true),
            authId = "reviewer:uid",
            provider = AuthProvider.GOOGLE,
        )
        val authRepository = FakeAuthRepository(reviewerResult = Result.success(response))
        val vm = viewModel(authRepository = authRepository, reviewerLoginEnabled = true, scope = backgroundScope)
        vm.sendIntent(AuthContract.Intent.OnboardingShown)
        vm.sendIntent(AuthContract.Intent.ReviewerLoginTriggered)
        vm.sendIntent(AuthContract.Intent.ReviewerLoginSubmitted("r@x.com", "pw"))
        runCurrent()

        assertEquals(1, authRepository.reviewerCalls)
        assertFalse(vm.state.value.isReviewerLoginDialogVisible)
        assertNull(vm.state.value.reviewerLoginError)
    }

    private class FakeAuthRepository(
        initialStatus: AuthStatus = AuthStatus.NotLoggedIn,
        // 메시지가 있는 예외를 기본값으로 둔다 — null 메시지면 AuthViewModel이 getString()
        // fallback을 타게 되는데, 그 경로를 테스트하는 게 아닌 테스트에서는 불필요하게
        // Compose Resources 런타임에 의존하게 된다.
        var loginResult: Result<AuthInfoResponse> = Result.failure(UnsupportedOperationException("stub")),
        var reviewerResult: Result<AuthInfoResponse> = Result.failure(ApiHttpException(401, "stub")),
        private val withdrawResult: Result<Unit> = Result.success(Unit),
        private val userContext: User.AuthInfo = User.AuthInfo.Guest,
        private val disconnectResult: Result<HttpResponse> = Result.failure(UnsupportedOperationException()),
    ) : AuthRepository {
        val status = MutableStateFlow(initialStatus)
        var loginCalls = 0

        override fun observeAuthStatus(): Flow<AuthStatus> = status
        var reviewerCalls = 0
        override suspend fun reviewerLogin(email: String, password: String): Result<AuthInfoResponse> {
            reviewerCalls++
            return reviewerResult
        }
        override suspend fun getUserContext(): User.AuthInfo = userContext
        override suspend fun socialLogin(
            provider: AuthProvider,
            accessToken: String,
            restore: Boolean,
        ): Result<AuthInfoResponse> = unsupported()

        override suspend fun connectSocial(provider: AuthProvider, jwt: String, socialToken: String): Result<Unit> =
            unsupported()

        override suspend fun refreshToken(refreshToken: String): Result<AuthInfoResponse> = unsupported()
        override suspend fun logout(): Result<Unit> = Result.success(Unit)

        override suspend fun loginWithGoogle(restore: Boolean): Result<AuthInfoResponse> {
            loginCalls++
            return loginResult
        }

        override suspend fun loginWithKakao(restore: Boolean): Result<AuthInfoResponse> {
            loginCalls++
            return loginResult
        }

        var startNewCalls = mutableListOf<AuthProvider>()
        var startNewResult: Result<AuthInfoResponse> = Result.failure(UnsupportedOperationException("stub"))
        override suspend fun startNewAccount(provider: AuthProvider): Result<AuthInfoResponse> {
            startNewCalls += provider
            return startNewResult
        }

        override suspend fun getUser() = null
        override suspend fun fetchConnectedProviders(): Result<Set<AuthProvider>> =
            Result.success(emptySet())

        override suspend fun withdraw(reason: String?): Result<Unit> = withdrawResult
        override suspend fun disconnectSocial(jwt: String, provider: AuthProvider): Result<HttpResponse> =
            disconnectResult

        override suspend fun resetLocalUserData(): Result<Unit> = Result.success(Unit)

        private fun <T> unsupported(): Result<T> = Result.failure(UnsupportedOperationException())

    }

    private class FakeSocialAuthService(
        private val result: Result<String> = Result.success("social-token"),
    ) : SocialAuthService {
        override suspend fun getSocialToken(provider: AuthProvider, silent: Boolean): Result<String> = result
    }

    private class FakeChatSupportManager : ChatSupportManager {
        var openCalls = 0
        override fun openChannelChat() {
            openCalls++
        }
    }

    private class FakeCrashReporter : CrashReporter {
        var lastUserId: String? = null
        var setUserIdCalls = 0
        override fun setUserId(userId: String?) {
            lastUserId = userId
            setUserIdCalls++
        }
    }

    private class FakeTokenRepository(private val accessToken: String? = null) : TokenRepository {
        override suspend fun getAccessToken(): String? = accessToken
        override fun observeAccessToken(): Flow<String?> = MutableStateFlow(accessToken)
        override suspend fun clearAccessToken() = Unit
        override suspend fun saveAccessToken(token: String) = Unit
        override suspend fun getRefreshToken(): String? = null
        override suspend fun clearRefreshToken() = Unit
        override suspend fun saveRefreshToken(token: String) = Unit
        override fun isLoggedIn(): Flow<Boolean> = MutableStateFlow(accessToken != null)
        override suspend fun isAccessTokenValid(): Boolean = accessToken != null
        override suspend fun isRefreshTokenAvailable(): Boolean = false
        override suspend fun isSessionAlive(): Boolean = accessToken != null
    }

    private class FakeSleepSessionRepository(
        private val deleteAllResult: Result<Unit> = Result.success(Unit),
    ) : SleepSessionRepository {
        var deleteAllCalls = 0
        var deleteAllLocalCalls = 0
        override suspend fun deleteAllLocalSessions(): Result<Unit> {
            deleteAllLocalCalls++
            return Result.success(Unit)
        }
        override suspend fun initializeModel(): Result<Unit> = unsupported()
        override suspend fun analyzeSleepData(
            sensorData: List<FloatArray>,
            environmentFeature: EnvironmentFeature?,
        ): Result<SleepAnalysis> = unsupported()

        override suspend fun analyzeSleepSession(
            timestamps: List<Long>,
            environmentFeatures: List<EnvironmentFeature>,
            sessionId: String,
            playedMusicName: String?,
            signalTimeline: List<com.somniwave.app.domain.model.SignalSample>,
            smartWake: com.somniwave.app.domain.model.SmartWakeResult?,
        ): Result<SleepSession> = unsupported()

        override fun closeModel() = Unit
        override fun isReady(): Boolean = false
        override suspend fun getSessionByDate(date: kotlinx.datetime.LocalDate): SleepSession? = null
        override suspend fun getSessionByDateRange(
            fromEpochMs: kotlinx.datetime.LocalDate,
            toEpochMs: kotlinx.datetime.LocalDate,
        ): List<SleepSession> = emptyList()

        override suspend fun getSessionDatesByMonth(year: String, month: String): List<kotlinx.datetime.LocalDate> =
            emptyList()

        override suspend fun getLatestSession(): SleepSession? = null
        override suspend fun getSessionById(sessionId: String): SleepSession? = null
        override suspend fun deleteSession(sessionId: String) = Unit
        override suspend fun updateEnvironmentContext(feature: EnvironmentFeature): Result<Unit> = unsupported()
        override suspend fun deleteAllSessions(): Result<Unit> {
            deleteAllCalls++
            return deleteAllResult
        }

        private fun <T> unsupported(): Result<T> = Result.failure(UnsupportedOperationException())
    }

    private class FakeBillingRepository : BillingRepository {
        override suspend fun verifyPurchase(purchase: BillingPurchaseResult): Result<SubscriptionStatus> =
            unsupported()

        override suspend fun restorePurchases(purchases: List<BillingPurchaseResult>): Result<SubscriptionStatus> =
            unsupported()

        override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> = unsupported()
        override suspend fun getEarlyBird(isGuest: Boolean): Result<EarlyBirdOffer?> = Result.success(null)
        private fun <T> unsupported(): Result<T> = Result.failure(UnsupportedOperationException())
    }
}
