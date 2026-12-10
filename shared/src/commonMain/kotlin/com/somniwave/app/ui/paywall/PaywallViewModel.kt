package com.somniwave.app.ui.paywall

import com.somniwave.app.domain.model.BillingProducts
import com.somniwave.app.domain.model.BillingProductDetails
import com.somniwave.app.domain.model.BillingPurchaseState
import com.somniwave.app.domain.model.User
import com.somniwave.app.domain.repository.AuthRepository
import com.somniwave.app.domain.repository.BillingRepository
import com.somniwave.app.platform.AnalyticsEvent
import com.somniwave.app.platform.AnalyticsTracker
import com.somniwave.app.platform.NoOpAnalyticsTracker
import com.somniwave.app.platform.PlayBillingManager
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.early_bird_toast_expired
import com.somniwave.app.resources.paywall_error_load_failed
import com.somniwave.app.resources.paywall_error_purchase_failed
import com.somniwave.app.resources.paywall_error_restore_failed
import com.somniwave.app.resources.paywall_toast_no_purchase_to_restore
import com.somniwave.app.resources.paywall_toast_purchase_pending
import com.somniwave.app.resources.paywall_toast_purchase_syncing
import com.somniwave.app.resources.paywall_toast_restored
import com.somniwave.app.resources.paywall_toast_subscribed
import com.somniwave.app.ui.common.AppScopedScreenModel
import com.somniwave.app.util.BillingPeriod
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

private const val PREMIUM_RECHECK_DELAY_MS = 2_000L

/** 페이월 ViewModel: 상품 조회, 결제와 서버 검증, 구매 복원. */
class PaywallViewModel(
    private val billingRepository: BillingRepository,
    private val playBillingManager: PlayBillingManager,
    private val authRepository: AuthRepository,
    private val analytics: AnalyticsTracker = NoOpAnalyticsTracker,
    scope: CoroutineScope? = null,
    // 앱 전체의 프리미엄 판정(PremiumGate). 페이월이 자기 사본만 들고 있으면 다른 경로로 구독이
    // 반영되거나 만료돼도 버튼·배지가 그대로 남는다.
    private val premiumFlow: StateFlow<Boolean>? = null,
) : AppScopedScreenModel(scope) {

    // 예전에는 여기서 selectedProductId 를 "dive_premium_yearly" 로 못 박았다. 실제로 내려오는
    // 상품 ID 는 "dive_premium" 하나뿐이라 영영 매칭되지 않았고, selectedProduct 가 항상 null
    // 이라 갱신 고지문과 체험 CTA 가 한 번도 렌더되지 않았다. 기본 선택은 상품을 받아 본 뒤
    // loadPaywall() 에서 정한다.
    private val _state = MutableStateFlow(PaywallContract.State())
    val state = _state.asStateFlow()

    private val _effect = MutableSharedFlow<PaywallContract.Effect>()
    val effect = _effect.asSharedFlow()

    private val _intentChannel = Channel<PaywallContract.Intent>(Channel.BUFFERED)

    init {
        _intentChannel.receiveAsFlow()
            .onEach { processIntent(it) }
            .launchIn(modelScope)
        premiumFlow
            ?.onEach { premium -> _state.update { it.copy(isPremium = premium) } }
            ?.launchIn(modelScope)
    }

    /** 화면 동작을 받아 순서대로 처리한다. */
    fun sendIntent(intent: PaywallContract.Intent) {
        modelScope.launch { _intentChannel.send(intent) }
    }

    /** 인텐트 하나를 처리한다. */
    private suspend fun processIntent(intent: PaywallContract.Intent) = when (intent) {
        is PaywallContract.Intent.LoadPaywall -> loadPaywall()
        is PaywallContract.Intent.Viewed ->
            analytics.track(AnalyticsEvent.PaywallView(intent.trigger.value))
        is PaywallContract.Intent.SelectPlan -> {
            _state.update { it.copy(selectedPlanId = intent.planId) }
        }

        is PaywallContract.Intent.SubscribeClicked -> subscribe()
        is PaywallContract.Intent.RestoreClicked -> restore()
        is PaywallContract.Intent.DismissError -> {
            _state.update { it.copy(errorMessage = null) }
        }
        is PaywallContract.Intent.EarlyBirdExpired -> {
            if (_state.value.earlyBird != null) {
                loadPaywall()
                _effect.emit(PaywallContract.Effect.ShowToast(getString(Res.string.early_bird_toast_expired)))
            }
            Unit
        }
    }

    /** 사용자 상태와 요금제 분기를 확인하고 보여줄 상품을 고른다. 상품이 없으면 오류 문구를 띄운다. */
    private suspend fun loadPaywall() {
        _state.update { it.copy(isLoading = true) }

        val userContext = authRepository.getUserContext()
        val isGuest = userContext is User.AuthInfo.Guest
        val currentUser = authRepository.getUser()

        val productsResult =
            runCatching { playBillingManager.queryProductDetails(BillingProducts.ALL_PRODUCTS) }
                .onFailure { Napier.e("구독 상품 조회 실패: ${it.message}", it) }

        // 24시간 얼리버드: 서버가 창을 정한다. 확인하지 못하면(실패) 할인을 약속하지 않고 정가만 보여준다.
        val earlyBird = billingRepository.getEarlyBird(isGuest)
            .onFailure { Napier.e("얼리버드 조회 실패: ${it.message}", it) }
            .getOrNull()
        val products = selectPlanCards(productsResult.getOrDefault(emptyList()), earlyBirdEligible = earlyBird != null)
        // 창은 열렸는데(배너는 보이는데) 얼리버드 카드가 없으면 원인을 남긴다. 할인가는 Play 오퍼에서만
        // 가져온다 — 서버 문자열로 지어 보여주면 실제 결제 금액과 어긋날 수 있다.
        if (earlyBird != null) {
            earlyBirdCardIssue(productsResult.getOrDefault(emptyList()))?.let { issue ->
                Napier.w("얼리버드 창은 열렸지만 카드가 없음: $issue")
                QaLog.log(QaEvent.BILL_PRODUCTS, "earlyBirdIssue" to issue)
            }
        }

        QaLog.log(
            QaEvent.BILL_PRODUCTS,
            "queryOk" to productsResult.isSuccess,
            "returned" to productsResult.getOrNull()?.size,
            "earlyBird" to (earlyBird != null),
            "guest" to isGuest,
            "shown" to products.joinToString(";") {
                "${it.planId}|${it.priceAmountMicros / 1_000_000}${it.currencyCode}|${it.billingPeriodIso8601}|trial=${it.freeTrialPeriodIso8601 ?: "-"}"
            },
        )

        // 상품 조회가 실패하거나 일부만 돌아오면 플랜 카드와 플랜 비교 영역이 조용히 사라져
        // 화면이 원인 없이 비어 보인다. 실패를 삼키지 말고 사용자에게 드러낸다.
        val missingProducts = BillingProducts.ALL_PRODUCTS.filterNot { id ->
            products.any { it.productId == id }
        }
        val loadErrorMessage = when {
            productsResult.isFailure ->
                getString(Res.string.paywall_error_load_failed)

            products.isEmpty() ->
                getString(Res.string.paywall_error_load_failed)

            missingProducts.isNotEmpty() -> {
                Napier.w("구독 상품 일부 누락: $missingProducts")
                getString(Res.string.paywall_error_load_failed)
            }

            else -> null
        }

        _state.update {
            it.copy(
                isLoading = false,
                products = products,
                isGuest = isGuest,
                isPremium = currentUser?.isPremium == true,
                earlyBird = earlyBird,
                errorMessage = loadErrorMessage ?: it.errorMessage,
                // 아무것도 선택되지 않은 화면을 보여주지 않는다. 이미 고른 플랜이 여전히
                // 유효하면 지키고, 아니면 연간(정렬상 첫 번째)을 기본으로 고른다.
                // 🐛 이전 선택은 planId 가 아니라 **결제 주기**로 이어 간다. ViewModel 이 싱글톤이라
                // 예전에 체험 오퍼가 없던 base plan id("…-yearly")가 남아 있으면, 지금은 체험 오퍼
                // ("…-yearly:free-trial")가 내려와도 base plan 이 계속 선택돼 "구독 시작하기"가 떴다.
                selectedPlanId = it.products
                    .firstOrNull { p -> p.planId == it.selectedPlanId }
                    ?.let { previous ->
                        products.firstOrNull { p ->
                            p.billingPeriodIso8601.equals(previous.billingPeriodIso8601, ignoreCase = true)
                        }
                    }
                    ?.planId
                    ?: products.firstOrNull()?.planId.orEmpty(),
            )
        }
    }

    /** 결제 화면을 띄우고, 구매가 끝나면 서버에서 검증해 프리미엄을 켠다. */
    private suspend fun subscribe() {
        // 🐛 버그 수정: _state.value.isGuest는 LoadPaywall이 처리된 뒤에만 채워진다(기본값
        // false). 화면 진입 직후 LoadPaywall이 아직 처리되기 전에 SubscribeClicked가 먼저
        // 오면(예: 빠른 연타, 또는 화면 재사용) 이 값이 stale한 false로 남아 게스트도 결제
        // 플로우로 들어갔다. loadPaywall()과 같은 방식으로 매번 직접 조회해 판단한다.
        val isGuest = authRepository.getUserContext() is User.AuthInfo.Guest
        _state.update { it.copy(isGuest = isGuest) }
        if (isGuest) {
            _effect.emit(PaywallContract.Effect.RequireLogin); return
        }
        if (_state.value.isPurchasing) return
        _state.update { it.copy(isPurchasing = true, errorMessage = null) }

        // 결제창을 띄우기 전에 고른 요금제를 붙잡아 둔다(성공 이벤트에도 같은 값을 쓴다).
        val selected = _state.value.products.firstOrNull { it.planId == _state.value.selectedPlanId }

        // 얼리버드 카드를 골랐으면 결제 직전에 서버로 창을 다시 확인한다. 화면을 오래 열어 둔 사이 끝났으면
        // 할인가 결제창을 띄우지 않고 정가 페이월로 바꾼다.
        if (selected?.isEarlyBird == true) {
            val stillOpen = billingRepository.getEarlyBird(isGuest = false).getOrNull() != null
            if (!stillOpen) {
                _state.update { it.copy(isPurchasing = false) }
                loadPaywall()
                _effect.emit(PaywallContract.Effect.ShowToast(getString(Res.string.early_bird_toast_expired)))
                return
            }
        }
        val billingPeriod = selected?.billingPeriodIso8601?.uppercase().orEmpty()
        val hasTrial = !selected?.freeTrialPeriodIso8601.isNullOrBlank()
        analytics.track(AnalyticsEvent.SubscribeClick(billingPeriod, hasTrial))

        var failed = false
        QaLog.log(QaEvent.BILL_LAUNCH, "planId" to _state.value.selectedPlanId, "period" to billingPeriod, "trial" to hasTrial)
        val purchase =
            runCatching { playBillingManager.launchPurchaseFlow(_state.value.selectedPlanId) }
                .onFailure { Napier.e("구매 플로우 실패: ${it.message}", it); failed = true }
                .getOrNull()
        QaLog.log(
            QaEvent.BILL_RESULT,
            "result" to when {
                failed -> "error"
                purchase == null -> "cancelled_or_unavailable"
                purchase.state == BillingPurchaseState.PENDING -> "pending"
                else -> "purchased"
            },
            "productId" to purchase?.productId,
            "hasPurchaseToken" to purchase?.purchaseToken?.isNotBlank(),
        )

        // 결제수단이 즉시 확정되지 않는 경우(일부 간편결제 등) Play가 PENDING으로 돌려준다.
        // 아직 결제가 끝난 게 아니므로 검증을 걸거나 "구독 시작됨"으로 표시하면 안 된다 —
        // 실제 승인은 나중에 서버가 RTDN으로 받아 반영한다.
        if (purchase != null && purchase.state == BillingPurchaseState.PENDING) {
            _state.update { it.copy(isPurchasing = false) }
            _effect.emit(PaywallContract.Effect.ShowToast(getString(Res.string.paywall_toast_purchase_pending)))
            return
        }

        // 정상 반환이면 기존 경로, 취소/실패면 Play에 이미 결제된 구독이 있는지 확인한다.
        val targets = if (purchase != null) listOf(purchase)
        else runCatching { playBillingManager.queryActivePurchases() }
            .getOrDefault(emptyList())
            .filter { it.state == BillingPurchaseState.PURCHASED }
        Napier.d("targets=$targets")

        if (targets.isEmpty()) {
            _state.update {
                it.copy(
                    isPurchasing = false,
                    errorMessage = if (failed) getString(Res.string.paywall_error_purchase_failed) else null,
                )
            }
            return
        }

        val result = if (purchase != null) billingRepository.verifyPurchase(purchase)
        else billingRepository.restorePurchases(targets)

        result
            .onSuccess { status ->
                QaLog.log(
                    if (purchase != null) QaEvent.BILL_VERIFY else QaEvent.BILL_RESTORE,
                    "result" to "ok", "premium" to status.isPremium, "status" to status.status,
                    "expiryAt" to status.expiryTimeMillis, "willRenew" to status.willRenew, "where" to "subscribe",
                )
                // 🐛 버그 수정: 검증 응답이 성공이어도 서버가 아직 구독을 인정하지 않았을(isPremium=false)
                // 수 있다. 예전엔 이 값을 보지 않고 "구독 시작" 토스트를 띄워, 화면은 그대로 무료인데
                // 구독했다고만 알리는 불일치가 났다. 한 번 더 확인하고, 그래도 아니면 반영 대기로 안내한다.
                val confirmed = status.isPremium || recheckPremium()
                _state.update { it.copy(isPurchasing = false, isPremium = confirmed) }
                analytics.track(
                    AnalyticsEvent.SubscriptionStart(
                        billingPeriod = billingPeriod,
                        hasTrial = hasTrial,
                        earlyBird = selected?.isEarlyBird == true,
                    )
                )
                _effect.emit(
                    PaywallContract.Effect.ShowToast(
                        getString(if (confirmed) Res.string.paywall_toast_subscribed else Res.string.paywall_toast_purchase_syncing)
                    )
                )
                _effect.emit(PaywallContract.Effect.NavigateBack)
            }
            .onFailure { error ->
                _state.update {
                    it.copy(
                        isPurchasing = false,
                        errorMessage = getString(Res.string.paywall_error_purchase_failed)
                    )
                }
                QaLog.log(
                    if (purchase != null) QaEvent.BILL_VERIFY else QaEvent.BILL_RESTORE,
                    "result" to "fail", "error" to error::class.simpleName, "where" to "subscribe",
                )
                Napier.e("구매 검증 실패: ${error.message}", error)
            }
    }

    /** 서버 반영이 늦을 때를 위해 잠시 뒤 구독 상태를 한 번 더 조회한다. 결과는 로컬 캐시에도 기록된다. */
    private suspend fun recheckPremium(): Boolean {
        delay(PREMIUM_RECHECK_DELAY_MS)
        val premium = billingRepository.getSubscriptionStatus().getOrNull()?.isPremium == true
        QaLog.log(QaEvent.BILL_VERIFY, "recheck" to "done", "premium" to premium)
        return premium
    }

    /** 기기의 구독 구매를 서버에 다시 검증해 복원하고 결과를 토스트로 알린다. */
    private suspend fun restore() {
        if (_state.value.isRestoring) return
        _state.update { it.copy(isRestoring = true, errorMessage = null) }

        val purchases = runCatching { playBillingManager.queryActivePurchases() }
            .onFailure { Napier.e("구매 내역 조회 실패: ${it.message}", it) }
            .getOrDefault(emptyList())

        QaLog.log(QaEvent.BILL_RESTORE, "step" to "query", "purchases" to purchases.size)
        if (purchases.isEmpty()) {
            _state.update { it.copy(isRestoring = false) }
            _effect.emit(PaywallContract.Effect.ShowToast(getString(Res.string.paywall_toast_no_purchase_to_restore)))
            return
        }

        billingRepository.restorePurchases(purchases)
            .onSuccess { status ->
                QaLog.log(
                    QaEvent.BILL_RESTORE, "result" to "ok", "premium" to status.isPremium, "status" to status.status,
                    "expiryAt" to status.expiryTimeMillis, "where" to "restore_button",
                )
                _state.update { it.copy(isRestoring = false, isPremium = status.isPremium) }
                if (status.isPremium) analytics.track(AnalyticsEvent.RestoreSuccess)
                _effect.emit(
                    PaywallContract.Effect.ShowToast(
                        if (status.isPremium) getString(Res.string.paywall_toast_restored)
                        else getString(Res.string.paywall_toast_no_purchase_to_restore)
                    )
                )
                if (status.isPremium) _effect.emit(PaywallContract.Effect.NavigateBack)
            }
            .onFailure { error ->
                _state.update {
                    it.copy(
                        isRestoring = false,
                        errorMessage = getString(Res.string.paywall_error_restore_failed)
                    )
                }
                QaLog.log(QaEvent.BILL_RESTORE, "result" to "fail", "error" to error::class.simpleName, "where" to "restore_button")
                Napier.e("구매 복원 실패: ${error.message}", error)
            }
    }
}

/**
 * Play 에서 받은 오퍼들 중 화면에 올릴 카드(결제 주기마다 한 장, 긴 주기 먼저)를 고른다.
 *
 * 1. 화면에 올리는 base plan(월간·연간)만 남긴다.
 * 2. 얼리버드 창이 없으면 얼리버드 오퍼를 뺀다. 오퍼 자격이 "개발자 결정"이라 Play 는 늘 내려주므로
 *    여기서 걸러야 창이 끝난 뒤 할인가 결제가 막힌다.
 * 3. 같은 주기 안에서는 얼리버드 > 무료체험 > 할인 > 기본 요금제 순으로 하나만 남긴다.
 */
internal fun selectPlanCards(all: List<BillingProductDetails>, earlyBirdEligible: Boolean): List<BillingProductDetails> =
    all.filter { product -> BillingProducts.BASE_PLANS.any { product.matchesBasePlan(it) } }
        .filter { earlyBirdEligible || !it.isEarlyBird }
        .sortedWith(
            compareByDescending<BillingProductDetails> { it.isEarlyBird }
                .thenByDescending { !it.freeTrialPeriodIso8601.isNullOrBlank() }
                .thenByDescending { it.introPriceAmountMicros != null }
        )
        .distinctBy { it.billingPeriodIso8601.uppercase() }
        .sortedByDescending { BillingPeriod.approximateDays(it.billingPeriodIso8601) }

/**
 * 얼리버드 창이 열렸을 때 연간 카드에 할인가를 못 그리는 이유. 문제없으면 null.
 * - offer_not_returned: Play 가 `early-bird` 태그 오퍼를 내려주지 않음(콘솔에 없음·비활성·태그 누락)
 * - no_discount_phase: 오퍼는 왔지만 0원도 정가도 아닌 할인 단계(첫해 24,500)가 없음
 */
internal fun earlyBirdCardIssue(all: List<BillingProductDetails>): String? {
    val offers = all.filter { it.isEarlyBird }
    return when {
        offers.isEmpty() -> "offer_not_returned"
        offers.none { it.introPriceFormatted != null } -> "no_discount_phase"
        else -> null
    }
}
