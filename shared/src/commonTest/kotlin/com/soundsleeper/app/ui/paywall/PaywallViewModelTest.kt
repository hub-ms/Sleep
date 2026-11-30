package com.soundsleeper.app.ui.paywall

import com.soundsleeper.app.domain.model.BillingPurchaseResult
import com.soundsleeper.app.domain.model.PricingTier
import com.soundsleeper.app.domain.model.SubscriptionStatus
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.domain.repository.AuthRepository
import com.soundsleeper.app.domain.repository.BillingRepository
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.platform.AnalyticsEvent
import com.soundsleeper.app.platform.AnalyticsTracker
import com.soundsleeper.app.platform.NoOpAnalyticsTracker
import com.soundsleeper.app.platform.PlayBillingManager
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import com.soundsleeper.app.testing.awaitFirst
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [PaywallViewModel] 테스트.
 *
 * jvm 타겟의 [PlayBillingManager] actual은 테스트용 no-op 스텁이라
 * (queryProductDetails/queryActivePurchases 는 항상 빈 리스트, launchPurchaseFlow 는 항상
 * null) 실제 결제 성공/실패 경로(verifyPurchase 호출, 복원 성공)는 이 테스트 타겟에서
 * 재현할 수 없다 — PlayBillingManager가 인터페이스가 아니라 concrete expect/actual
 * 클래스라 테스트에서 다른 동작으로 바꿔 끼울 수 없기 때문이다. 여기서는 그 제약 밖에서
 * 안전하게 검증 가능한 로직(게스트 가드, 상태 전파, 순수 인텐트 처리)만 다룬다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PaywallViewModelTest {

    private fun viewModel(
        billingRepository: BillingRepository = FakeBillingRepository(),
        authRepository: AuthRepository = FakeAuthRepository(),
        analytics: AnalyticsTracker = NoOpAnalyticsTracker,
        scope: kotlinx.coroutines.CoroutineScope,
    ) = PaywallViewModel(
        billingRepository = billingRepository,
        playBillingManager = PlayBillingManager(),
        authRepository = authRepository,
        analytics = analytics,
        scope = scope,
    )

    private class RecordingAnalytics : AnalyticsTracker {
        val events = mutableListOf<AnalyticsEvent>()
        override fun track(event: AnalyticsEvent) { events += event }
        override fun setUserId(userId: String?) = Unit
    }

    @Test
    fun `화면이 열리면 띄운 지점과 함께 paywall_view 를 남긴다`() = runTest {
        val analytics = RecordingAnalytics()
        val vm = viewModel(analytics = analytics, scope = backgroundScope)
        runCurrent()

        vm.sendIntent(PaywallContract.Intent.Viewed(PaywallTrigger.LOCKED_MUSIC))
        runCurrent()

        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.PaywallView("locked_music")), analytics.events)
    }

    @Test
    fun `게스트의 구독 시도는 결제창 진입 이벤트를 남기지 않는다`() = runTest {
        val analytics = RecordingAnalytics()
        val vm = viewModel(
            authRepository = FakeAuthRepository(userContext = User.AuthInfo.Guest),
            analytics = analytics,
            scope = backgroundScope,
        )
        runCurrent()

        vm.sendIntent(PaywallContract.Intent.SubscribeClicked)
        runCurrent()

        assertTrue(analytics.events.none { it is AnalyticsEvent.SubscribeClick })
    }

    @Test
    fun `게스트는 구독 시도 시 로그인 요구 effect만 받고 결제는 시도되지 않는다`() = runTest {
        val vm = viewModel(authRepository = FakeAuthRepository(userContext = User.AuthInfo.Guest), scope = backgroundScope)
        val effects = mutableListOf<PaywallContract.Effect>()
        val collector = backgroundScope.launch { effects += vm.effect.first() }
        runCurrent()

        vm.sendIntent(PaywallContract.Intent.SubscribeClicked)
        runCurrent()

        assertEquals(listOf<PaywallContract.Effect>(PaywallContract.Effect.RequireLogin), effects)
        assertFalse(vm.state.value.isPurchasing)
        collector.cancel()
    }

    @Test
    fun `구매할 게 없으면 복원 시도는 안내 토스트만 띄우고 끝난다`() = runTest {
        val vm = viewModel(scope = backgroundScope)
        val effect = backgroundScope.async { vm.effect.first() }
        runCurrent()

        vm.sendIntent(PaywallContract.Intent.RestoreClicked)

        // 토스트 문구는 getString()을 거치므로 실제 시간으로 기다린다(testing/Await.kt 참고).
        val received = withContext(Dispatchers.Default) { withTimeout(5.seconds) { effect.await() } }
        assertTrue(received is PaywallContract.Effect.ShowToast)
        assertFalse(vm.state.value.isRestoring)
    }

    @Test
    fun `로드하면 게스트 여부와 프리미엄 여부가 인증 저장소 기준으로 반영된다`() = runTest {
        val premiumUser = User(
            userId = 1L, email = "a@a.com", nickname = "n",
            isPremium = true, isActive = true, lastLoginAt = null,
            createdAt = LocalDateTime(2026, 1, 1, 0, 0), updatedAt = null,
        )
        val vm = viewModel(
            authRepository = FakeAuthRepository(
                userContext = User.AuthInfo.Member(memberEmail = "a@a.com", authId = "1", provider = AuthProvider.GOOGLE),
                user = premiumUser,
            ),
            scope = backgroundScope,
        )
        runCurrent()

        vm.sendIntent(PaywallContract.Intent.LoadPaywall)
        val state = vm.state.awaitFirst { !it.isLoading && it.errorMessage != null }

        assertFalse(state.isGuest)
        assertTrue(state.isPremium)
    }

    @Test
    fun `상품 조회가 비어있으면 로드 에러 메시지가 채워진다`() = runTest {
        // jvm PlayBillingManager 스텁은 항상 빈 상품 목록을 돌려주므로, 이 경로는 항상
        // "불러오기 실패" 메시지로 귀결된다(PaywallViewModel.loadPaywall 의 products.isEmpty() 분기).
        val vm = viewModel(scope = backgroundScope)
        runCurrent()

        vm.sendIntent(PaywallContract.Intent.LoadPaywall)
        val state = vm.state.awaitFirst { it.errorMessage != null }

        assertTrue(state.products.isEmpty())
        assertEquals(true, state.errorMessage?.isNotBlank())
    }

    @Test
    fun `플랜 선택 인텐트는 선택된 플랜 id만 바꾼다`() = runTest {
        val vm = viewModel(scope = backgroundScope)
        runCurrent()

        vm.sendIntent(PaywallContract.Intent.SelectPlan("yearly_plan"))
        runCurrent()

        assertEquals("yearly_plan", vm.state.value.selectedPlanId)
    }

    @Test
    fun `에러 닫기 인텐트는 에러 메시지를 지운다`() = runTest {
        val vm = viewModel(scope = backgroundScope)
        runCurrent()
        vm.sendIntent(PaywallContract.Intent.LoadPaywall) // 에러 메시지를 채워 둔다(빈 상품 목록).
        vm.state.awaitFirst { it.errorMessage != null }

        vm.sendIntent(PaywallContract.Intent.DismissError)
        runCurrent()

        assertNull(vm.state.value.errorMessage)
    }

    // ── Fakes ──────────────────────────────────────────────────────────

    private class FakeAuthRepository(
        private val userContext: User.AuthInfo = User.AuthInfo.Guest,
        private val user: User? = null,
    ) : AuthRepository {
        override fun observeAuthStatus(): Flow<com.soundsleeper.app.domain.model.AuthStatus> =
            MutableStateFlow(com.soundsleeper.app.domain.model.AuthStatus.NotLoggedIn)

        override suspend fun getUserContext(): User.AuthInfo = userContext
        override suspend fun socialLogin(
            provider: AuthProvider,
            accessToken: String,
            restore: Boolean,
        ): Result<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse> = unsupported()

        override suspend fun connectSocial(provider: AuthProvider, jwt: String, socialToken: String): Result<Unit> =
            unsupported()

        override suspend fun refreshToken(refreshToken: String): Result<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse> =
            unsupported()

        override suspend fun logout(): Result<Unit> = unsupported()
        override suspend fun loginWithGoogle(restore: Boolean): Result<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse> =
            unsupported()

        override suspend fun loginWithKakao(restore: Boolean): Result<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse> =
            unsupported()

        override suspend fun getUser(): User? = user
        override suspend fun fetchConnectedProviders(): Result<Set<AuthProvider>> = unsupported()
        override suspend fun withdraw(reason: String?): Result<Unit> = unsupported()
        override suspend fun disconnectSocial(jwt: String, provider: AuthProvider): Result<HttpResponse> = unsupported()
        override suspend fun resetLocalUserData(): Result<Unit> = unsupported()

        private fun <T> unsupported(): Result<T> = Result.failure(UnsupportedOperationException())

        override suspend fun updateNickname(nickname: String): Result<User> =
            Result.failure(UnsupportedOperationException("not used in this test"))
    }

    // ── 얼리버드 안내 ────────────────────────────────────────────────────

    private val member = User.AuthInfo.Member(memberEmail = "a@a.com", authId = "1", provider = AuthProvider.GOOGLE)

    @Test
    fun `게스트는 공개 요금제로 판정하고 전환 전이면 가입 유도 안내를 받는다`() = runTest {
        val billing = FakeBillingRepository(
            publicTier = Result.success(PricingTier(legacyEligible = true, earlyBirdOpen = true)),
        )
        val vm = viewModel(
            billingRepository = billing,
            authRepository = FakeAuthRepository(userContext = User.AuthInfo.Guest),
            scope = backgroundScope,
        )
        runCurrent()

        vm.sendIntent(PaywallContract.Intent.LoadPaywall)
        val state = vm.state.awaitFirst { !it.isLoading && it.errorMessage != null }

        assertEquals(EarlyBirdStatus.OPEN_FOR_SIGNUP, state.earlyBird)
        assertEquals(1, billing.publicTierCalls)
        assertEquals(0, billing.memberTierCalls)
    }

    @Test
    fun `얼리버드 코호트 회원은 확보 안내를 받는다`() = runTest {
        val billing = FakeBillingRepository(
            memberTier = Result.success(PricingTier(legacyEligible = true, earlyBirdOpen = false)),
        )
        val vm = viewModel(
            billingRepository = billing,
            authRepository = FakeAuthRepository(userContext = member),
            scope = backgroundScope,
        )
        runCurrent()

        vm.sendIntent(PaywallContract.Intent.LoadPaywall)
        val state = vm.state.awaitFirst { !it.isLoading && it.errorMessage != null }

        assertEquals(EarlyBirdStatus.LOCKED, state.earlyBird)
        assertEquals(1, billing.memberTierCalls)
        assertEquals(0, billing.publicTierCalls)
    }

    @Test
    fun `요금제 조회에 실패하면 얼리버드 안내를 띄우지 않는다`() = runTest {
        val vm = viewModel(
            billingRepository = FakeBillingRepository(memberTier = Result.failure(IllegalStateException())),
            authRepository = FakeAuthRepository(userContext = member),
            scope = backgroundScope,
        )
        runCurrent()

        vm.sendIntent(PaywallContract.Intent.LoadPaywall)
        val state = vm.state.awaitFirst { !it.isLoading && it.errorMessage != null }

        assertNull(state.earlyBird)
    }

    private class FakeBillingRepository(
        private val memberTier: Result<PricingTier> = Result.success(PricingTier(legacyEligible = true)),
        private val publicTier: Result<PricingTier> = Result.success(PricingTier(legacyEligible = true)),
    ) : BillingRepository {
        var memberTierCalls = 0
        var publicTierCalls = 0

        override suspend fun verifyPurchase(purchase: BillingPurchaseResult): Result<SubscriptionStatus> =
            unsupported()

        override suspend fun restorePurchases(purchases: List<BillingPurchaseResult>): Result<SubscriptionStatus> =
            unsupported()

        override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> = unsupported()
        override suspend fun getPricingTier(): Result<PricingTier> {
            memberTierCalls++
            return memberTier
        }

        override suspend fun getPublicPricingTier(): Result<PricingTier> {
            publicTierCalls++
            return publicTier
        }

        private fun <T> unsupported(): Result<T> = Result.failure(UnsupportedOperationException())
    }
}
