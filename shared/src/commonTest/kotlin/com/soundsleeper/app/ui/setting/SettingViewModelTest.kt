package com.soundsleeper.app.ui.setting

import com.soundsleeper.app.AppConfig
import com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse
import com.soundsleeper.app.domain.model.AuthStatus
import com.soundsleeper.app.domain.model.BillingPurchaseResult
import com.soundsleeper.app.domain.model.PricingTier
import com.soundsleeper.app.domain.model.SubscriptionStatus
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.domain.premium.PremiumGate
import com.soundsleeper.app.domain.repository.AuthRepository
import com.soundsleeper.app.domain.repository.BillingRepository
import com.soundsleeper.app.domain.repository.VersionRepository
import com.soundsleeper.app.enum_.AuthProvider
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import com.soundsleeper.app.ui.paywall.EarlyBirdStatus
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
    )

    @Test
    fun `게스트는 전환 전이면 지금 가입하면 얼리버드 안내를 받는다`() = runTest {
        val vm = settingViewModel(
            FakeBillingRepository(publicTier = PricingTier(legacyEligible = true, earlyBirdOpen = true)),
            backgroundScope,
        )

        vm.sendIntent(SettingContract.Intent.LoadEarlyBirdStatus(isGuest = true))
        runCurrent()

        assertEquals(EarlyBirdStatus.OPEN_FOR_SIGNUP, vm.state.value.earlyBird)
    }

    @Test
    fun `얼리버드 코호트 회원은 확보 안내를 받는다`() = runTest {
        val vm = settingViewModel(
            FakeBillingRepository(memberTier = PricingTier(legacyEligible = true, earlyBirdOpen = false)),
            backgroundScope,
        )

        vm.sendIntent(SettingContract.Intent.LoadEarlyBirdStatus(isGuest = false))
        runCurrent()

        assertEquals(EarlyBirdStatus.LOCKED, vm.state.value.earlyBird)
    }

    @Test
    fun `신가 코호트 회원에게는 얼리버드 안내가 없다`() = runTest {
        val vm = settingViewModel(FakeBillingRepository(), backgroundScope)

        vm.sendIntent(SettingContract.Intent.LoadEarlyBirdStatus(isGuest = false))
        runCurrent()

        assertNull(vm.state.value.earlyBird)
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

        override suspend fun updateNickname(nickname: String): Result<User> =
            Result.failure(UnsupportedOperationException("not used in this test"))
    }

    private class FakeBillingRepository(
        private val memberTier: PricingTier = PricingTier(legacyEligible = false),
        private val publicTier: PricingTier = PricingTier(legacyEligible = false),
    ) : BillingRepository {
        override suspend fun verifyPurchase(purchase: BillingPurchaseResult): Result<SubscriptionStatus> = Result.success(SubscriptionStatus(isPremium = false))
        override suspend fun restorePurchases(purchases: List<BillingPurchaseResult>): Result<SubscriptionStatus> = Result.success(SubscriptionStatus(isPremium = false))
        override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> = Result.success(SubscriptionStatus(isPremium = false))
        override suspend fun getPricingTier(): Result<PricingTier> = Result.success(memberTier)
        override suspend fun getPublicPricingTier(): Result<PricingTier> = Result.success(publicTier)
    }
}
