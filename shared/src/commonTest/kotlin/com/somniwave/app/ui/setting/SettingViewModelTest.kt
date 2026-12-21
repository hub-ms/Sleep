package com.somniwave.app.ui.setting

import com.somniwave.app.AppConfig
import com.somniwave.app.data.remote.dto.response.AuthInfoResponse
import com.somniwave.app.domain.model.AuthStatus
import com.somniwave.app.domain.model.BillingPurchaseResult
import com.somniwave.app.domain.model.EarlyBirdOffer
import com.somniwave.app.domain.model.SubscriptionStatus
import com.somniwave.app.domain.model.User
import com.somniwave.app.domain.premium.PremiumGate
import com.somniwave.app.domain.repository.AuthRepository
import com.somniwave.app.domain.repository.BillingRepository
import com.somniwave.app.domain.repository.VersionRepository
import com.somniwave.app.enum_.AuthProvider
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `checkLatestVersion updates isLatestVersion state correctly`() = runTest {
        val appConfig = AppConfig(
            baseUrl = "https://api.test",
            googleOAuthClientId = "client",
            kakaoChannelPublicId = "kakao",
            revenueCatApiKey = "rev",
            isDebug = true,
            versionName = "1.0.0",
        )
        val versionRepository = FakeVersionRepository("1.0.0")
        val authRepository = FakeAuthRepository()
        val billingRepository = FakeBillingRepository()
        val premiumGate = PremiumGate(authRepository, backgroundScope)

        val vm = SettingViewModel(
            appConfig = appConfig,
            versionRepository = versionRepository,
            billingRepository = billingRepository,
            premiumGate = premiumGate,
        )

        vm.sendIntent(SettingContract.Intent.CheckLatestVersion)
        runCurrent()

        assertTrue(vm.state.value.isLatestVersion)
        assertEquals("1.0.0", vm.state.value.latestVersion)
    }

    private fun settingViewModel(
        billingRepository: BillingRepository,
        scope: kotlinx.coroutines.CoroutineScope,
        activePlayProductIds: (suspend () -> List<String>)? = null,
    ) = SettingViewModel(
        appConfig = AppConfig(
            baseUrl = "https://api.test",
            googleOAuthClientId = "client",
            kakaoChannelPublicId = "kakao",
            revenueCatApiKey = "rev",
            isDebug = true,
            versionName = "1.0.0",
        ),
        versionRepository = FakeVersionRepository("1.0.0"),
        billingRepository = billingRepository,
        premiumGate = PremiumGate(FakeAuthRepository(), scope),
        activePlayProductIds = activePlayProductIds,
    )

    private suspend fun kotlinx.coroutines.test.TestScope.manageEffect(vm: SettingViewModel): SettingContract.Effect {
        val effects = mutableListOf<SettingContract.Effect>()
        val job = launch { vm.effect.collect { effects += it } }
        runCurrent()
        vm.sendIntent(SettingContract.Intent.ClickManageSubscription)
        runCurrent()
        job.cancel()
        return effects.single()
    }

    @Test
    fun `이 기기 Play 계정에 구독이 있으면 그 상품 상세로 간다`() = runTest {
        val vm = settingViewModel(FakeBillingRepository(serverProductId = "somniwave_premium"), backgroundScope) {
            listOf("somniwave_premium")
        }
        assertEquals(SettingContract.Effect.NavigateToSubscriptionManage("somniwave_premium"), manageEffect(vm))
    }

    @Test
    fun `서버는 프리미엄이어도 이 기기 Play 계정에 구독이 없으면 안내한다`() = runTest {
        val vm = settingViewModel(FakeBillingRepository(serverProductId = "somniwave_premium"), backgroundScope) {
            emptyList()
        }
        assertEquals(SettingContract.Effect.ShowSubscriptionNotOnThisAccount, manageEffect(vm))
    }

    @Test
    fun `Play 에 연결할 수 없으면 서버 상품 ID 로 연다`() = runTest {
        val vm = settingViewModel(FakeBillingRepository(serverProductId = "somniwave_premium"), backgroundScope) {
            error("billing unavailable")
        }
        assertEquals(SettingContract.Effect.NavigateToSubscriptionManage("somniwave_premium"), manageEffect(vm))
    }

    private val offer = EarlyBirdOffer(endsAtMillis = Long.MAX_VALUE / 2)

    @Test
    fun `창이 열려 있으면 게스트도 회원도 얼리버드 배너를 받는다`() = runTest {
        for (guest in listOf(true, false)) {
            val billing = FakeBillingRepository(earlyBird = offer)
            val vm = settingViewModel(billing, backgroundScope)

            vm.sendIntent(SettingContract.Intent.LoadEarlyBirdStatus(isGuest = guest))
            runCurrent()

            assertEquals(offer, vm.state.value.earlyBird)
            assertEquals(listOf(guest), billing.calls)
        }
    }

    @Test
    fun `창이 없으면 배너가 없다`() = runTest {
        assertNull(
            settingViewModel(FakeBillingRepository(), backgroundScope).also {
                it.sendIntent(SettingContract.Intent.LoadEarlyBirdStatus(isGuest = false))
                runCurrent()
            }.state.value.earlyBird
        )
    }

    private class FakeVersionRepository(private val latestVersion: String) : VersionRepository {
        override suspend fun getLatestVersion(): String = latestVersion
    }

    private class FakeAuthRepository : AuthRepository {
        private val status = MutableStateFlow<AuthStatus>(AuthStatus.NotLoggedIn)
        override fun observeAuthStatus(): Flow<AuthStatus> = status
        override suspend fun getUserContext(): User.AuthInfo = User.AuthInfo.Guest
        override suspend fun socialLogin(provider: AuthProvider, accessToken: String, restore: Boolean): Result<AuthInfoResponse> = unsupported()
        override suspend fun connectSocial(provider: AuthProvider, jwt: String, socialToken: String): Result<Unit> = unsupported()
        override suspend fun refreshToken(refreshToken: String): Result<AuthInfoResponse> = unsupported()
        override suspend fun logout(): Result<Unit> = Result.success(Unit)
        override suspend fun loginWithGoogle(restore: Boolean): Result<AuthInfoResponse> = unsupported()
        override suspend fun loginWithKakao(restore: Boolean): Result<AuthInfoResponse> = unsupported()
        override suspend fun getUser(): User? = null
        override suspend fun fetchConnectedProviders(): Result<Set<AuthProvider>> = unsupported()
        override suspend fun withdraw(reason: String?): Result<Unit> = Result.success(Unit)
        override suspend fun disconnectSocial(jwt: String, provider: AuthProvider): Result<HttpResponse> = unsupported()
        override suspend fun resetLocalUserData(): Result<Unit> = Result.success(Unit)
        private fun <T> unsupported(): Result<T> = Result.failure(UnsupportedOperationException())

    }

    private class FakeBillingRepository(
        private val earlyBird: EarlyBirdOffer? = null,
        private val serverProductId: String? = null,
    ) : BillingRepository {
        val calls = mutableListOf<Boolean>()
        override suspend fun verifyPurchase(purchase: BillingPurchaseResult): Result<SubscriptionStatus> = Result.success(SubscriptionStatus(isPremium = false))
        override suspend fun restorePurchases(purchases: List<BillingPurchaseResult>): Result<SubscriptionStatus> = Result.success(SubscriptionStatus(isPremium = false))
        override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> =
            Result.success(SubscriptionStatus(isPremium = serverProductId != null, productId = serverProductId))
        override suspend fun getEarlyBird(isGuest: Boolean): Result<EarlyBirdOffer?> {
            calls += isGuest
            return Result.success(earlyBird)
        }
    }
}
