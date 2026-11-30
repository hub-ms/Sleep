package com.soundsleeper.app.ui.report

import com.russhwolf.settings.MapSettings
import com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse
import com.soundsleeper.app.domain.model.AuthStatus
import com.soundsleeper.app.domain.model.BillingPurchaseResult
import com.soundsleeper.app.domain.model.EnvironmentFeature
import com.soundsleeper.app.domain.model.PricingTier
import com.soundsleeper.app.domain.model.SleepAdvice
import com.soundsleeper.app.domain.model.SleepAnalysis
import com.soundsleeper.app.domain.model.SleepSession
import com.soundsleeper.app.domain.model.SubscriptionStatus
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.domain.premium.PremiumGate
import com.soundsleeper.app.domain.repository.AuthRepository
import com.soundsleeper.app.domain.repository.BillingRepository
import com.soundsleeper.app.domain.repository.SleepAdviceRepository
import com.soundsleeper.app.domain.repository.SleepSessionRepository
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.util.SleepAdviceAnalyzer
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
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.todayIn
import kotlinx.datetime.minus
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class ReportViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        sleepSessionRepository: SleepSessionRepository = FakeSleepSessionRepository(),
        authRepository: AuthRepository = FakeAuthRepository(),
        sleepAdviceRepository: SleepAdviceRepository = FakeSleepAdviceRepository(),
        billingRepository: BillingRepository = FakeBillingRepository(),
        scope: kotlinx.coroutines.CoroutineScope,
    ): ReportViewModel {
        val premiumGate = PremiumGate(authRepository, scope)
        return ReportViewModel(
            sleepSessionRepository = sleepSessionRepository,
            authRepository = authRepository,
            sleepAdviceRepository = sleepAdviceRepository,
            billingRepository = billingRepository,
            premiumGate = premiumGate,
            settings = MapSettings(),
        )
    }

    @Test
    fun `SelectDate updates selected date in state`() = runTest {
        val vm = viewModel(scope = backgroundScope)
        runCurrent()

        val targetDate = LocalDate(2026, 3, 15)
        vm.sendIntent(ReportContract.Intent.SelectDate(targetDate))
        runCurrent()

        assertEquals(targetDate, vm.state.value.date)
    }

    @Test
    fun `PrevClicked advances date backward by given unit`() = runTest {
        val vm = viewModel(scope = backgroundScope)
        runCurrent()

        val initialDate = vm.state.value.date
        vm.sendIntent(ReportContract.Intent.PrevClicked(DateTimeUnit.DAY))
        runCurrent()

        // 일(day) 숫자 빼기는 월초(1일)에 깨진다. 날짜 연산으로 비교한다.
        assertEquals(initialDate.minus(1, DateTimeUnit.DAY), vm.state.value.date)
    }

    @Test
    fun `NextClicked advances date forward by given unit`() = runTest {
        val vm = viewModel(scope = backgroundScope)
        runCurrent()

        // 오늘에서는 다음으로 못 가므로(미래 금지) 과거 날짜에서 시작한다.
        val start = LocalDate(2026, 3, 31)
        vm.sendIntent(ReportContract.Intent.SelectDate(start))
        runCurrent()

        vm.sendIntent(ReportContract.Intent.NextClicked(DateTimeUnit.DAY))
        runCurrent()

        assertEquals(LocalDate(2026, 4, 1), vm.state.value.date)
    }

    @Test
    fun `오늘에서 다음을 눌러도 미래 날짜로 가지 않는다`() = runTest {
        val vm = viewModel(scope = backgroundScope)
        runCurrent()
        val today = kotlin.time.Clock.System.todayIn(kotlinx.datetime.TimeZone.currentSystemDefault())
        vm.sendIntent(ReportContract.Intent.SelectDate(today))
        runCurrent()

        vm.sendIntent(ReportContract.Intent.NextClicked(DateTimeUnit.DAY))
        runCurrent()
        assertEquals(today, vm.state.value.date)

        vm.sendIntent(ReportContract.Intent.NextClicked(DateTimeUnit.MONTH))
        runCurrent()
        assertEquals(today, vm.state.value.date)
    }

    @Test
    fun `측정 기록이 없으면 예시 리포트에 프리미엄 섹션용 데모가 채워진다`() = runTest {
        val vm = viewModel(scope = backgroundScope)
        runCurrent()

        vm.sendIntent(ReportContract.Intent.SelectDate(LocalDate(2026, 3, 15)))
        runCurrent()

        val state = vm.state.value
        assertTrue(state.isPreview)
        val demo = assertNotNull(state.previewDemo)
        assertEquals(6, demo.longTermTrend.size) // ReportViewModel.LONG_TERM_TREND_MONTHS
        // 장기 추세 데모는 나아지는 흐름이어야 한다.
        assertTrue(demo.longTermTrend.zipWithNext().all { (a, b) -> b.averageScore >= a.averageScore })
        assertTrue(demo.monthData.dailyScores.isNotEmpty())
        assertTrue(demo.prevWeekData.dailyScores.isNotEmpty())
    }

    @Test
    fun `ToggleCalendar updates calendar expansion state`() = runTest {
        val vm = viewModel(scope = backgroundScope)
        runCurrent()

        assertFalse(vm.state.value.isCalendarExpanded)

        vm.sendIntent(ReportContract.Intent.ToggleCalendar(true))
        runCurrent()

        assertTrue(vm.state.value.isCalendarExpanded)
    }

    // ── Fakes ──────────────────────────────────────────────────────────

    private class FakeSleepSessionRepository : SleepSessionRepository {
        override suspend fun initializeModel(): Result<Unit> = Result.success(Unit)
        override suspend fun analyzeSleepData(
            sensorData: List<FloatArray>,
            environmentFeature: EnvironmentFeature?,
        ): Result<SleepAnalysis> = Result.failure(UnsupportedOperationException())

        override suspend fun analyzeSleepSession(
            timestamps: List<Long>,
            environmentFeatures: List<EnvironmentFeature>,
            sessionId: String,
            playedMusicName: String?
        ): Result<SleepSession> = Result.failure(UnsupportedOperationException())

        override fun closeModel() = Unit
        override fun isReady(): Boolean = true
        override suspend fun getSessionByDate(date: LocalDate): SleepSession? = null
        override suspend fun getSessionByDateRange(
            fromEpochMs: LocalDate,
            toEpochMs: LocalDate
        ): List<SleepSession> = emptyList()

        override suspend fun getSessionDatesByMonth(year: String, month: String): List<LocalDate> = emptyList()
        override suspend fun getLatestSession(): SleepSession? = null
        override suspend fun getSessionById(sessionId: String): SleepSession? = null
        override suspend fun deleteSession(sessionId: String) = Unit
        override suspend fun updateEnvironmentContext(feature: EnvironmentFeature): Result<Unit> = Result.success(Unit)
        override suspend fun deleteAllSessions(): Result<Unit> = Result.success(Unit)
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

    private class FakeSleepAdviceRepository : SleepAdviceRepository {
        override suspend fun getAdvice(
            sessionId: String,
            findings: List<SleepAdviceAnalyzer.Finding>,
            dayOfWeek: String,
            context: com.soundsleeper.app.domain.model.SleepAdviceContext?,
        ): SleepAdvice = SleepAdvice(text = "Fake advice", isFromServer = false)

        override suspend fun getBriefing(): String? = null
    }

    private class FakeBillingRepository : BillingRepository {
        override suspend fun verifyPurchase(purchase: BillingPurchaseResult): Result<SubscriptionStatus> = Result.success(SubscriptionStatus(isPremium = false))
        override suspend fun restorePurchases(purchases: List<BillingPurchaseResult>): Result<SubscriptionStatus> = Result.success(SubscriptionStatus(isPremium = false))
        override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> = Result.success(SubscriptionStatus(isPremium = false))
        override suspend fun getPricingTier(): Result<PricingTier> = Result.success(PricingTier(legacyEligible = false))
        override suspend fun getPublicPricingTier(): Result<PricingTier> = Result.success(PricingTier(legacyEligible = false))
    }
}
