package com.soundsleeper.app.service_new

import com.google.api.services.androidpublisher.model.AutoRenewingPlan
import com.google.api.services.androidpublisher.model.SubscriptionPurchaseLineItem
import com.google.api.services.androidpublisher.model.SubscriptionPurchaseV2
import com.soundsleeper.app.config.PricingProperties
import com.soundsleeper.app.data.remote.dto.request.PurchaseVerifyRequest
import com.soundsleeper.app.entity_new.SubscriptionEntity
import com.soundsleeper.app.entity_new.SubscriptionStatusType
import com.soundsleeper.app.entity_new.UserEntity
import com.soundsleeper.app.exception.BillingException
import com.soundsleeper.app.repository_new.SubscriptionJpaRepository
import com.soundsleeper.app.repository_new.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Optional

/**
 * [SubscriptionService]의 구매 검증·구독 상태 조회 핵심 경로를 순수 Mockito 단위 테스트로
 * 검증한다. Spring 컨텍스트를 띄우지 않으므로 빠르고, 실제 결제 흐름에서 가장 위험한
 * 분기(토큰 중복 귀속, 상품 불일치)를 직접 재현한다.
 */
class SubscriptionServiceTest {

    private val googlePlayBillingService = mock(GooglePlayBillingService::class.java)
    private val subscriptionRepository = mock(SubscriptionJpaRepository::class.java)
    private val userRepository = mock(UserJpaRepository::class.java)
    private lateinit var service: SubscriptionService

    @BeforeEach
    fun setUp() {
        service = SubscriptionService(
            googlePlayBillingService,
            subscriptionRepository,
            userRepository,
            PricingProperties(legacyCutoffAt = null),
        )
    }

    private fun purchaseWithLineItem(
        productId: String = "somniwave_premium",
        state: String = "SUBSCRIPTION_STATE_ACTIVE",
    ) = SubscriptionPurchaseV2().apply {
        subscriptionState = state
        acknowledgementState = "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED"
        lineItems = listOf(
            SubscriptionPurchaseLineItem().apply {
                this.productId = productId
                latestSuccessfulOrderId = "order-1"
                autoRenewingPlan = AutoRenewingPlan().apply { autoRenewEnabled = true }
            }
        )
    }

    @Test
    fun `다른 계정에 이미 귀속된 구매 토큰이면 TokenAlreadyBound를 던진다`() {
        val request = PurchaseVerifyRequest(productId = "somniwave_premium", purchaseToken = "tok-1")
        `when`(subscriptionRepository.findByPurchaseToken("tok-1")).thenReturn(
            SubscriptionEntity(
                userId = 999L,
                productId = "somniwave_premium",
                purchaseToken = "tok-1",
                status = SubscriptionStatusType.ACTIVE,
            )
        )

        assertThrows(BillingException.TokenAlreadyBound::class.java) {
            service.verifyAndGrant(userId = 1L, request = request)
        }
    }

    @Test
    fun `요청한 상품과 일치하는 라인아이템이 없으면 ProductMismatch를 던진다`() {
        val request = PurchaseVerifyRequest(productId = "wrong_product", purchaseToken = "tok-2")
        `when`(subscriptionRepository.findByPurchaseToken("tok-2")).thenReturn(null)
        `when`(googlePlayBillingService.getSubscriptionPurchase("tok-2"))
            .thenReturn(purchaseWithLineItem(productId = "somniwave_premium"))

        assertThrows(BillingException.ProductMismatch::class.java) {
            service.verifyAndGrant(userId = 1L, request = request)
        }
    }

    @Test
    fun `Google Play 조회 실패는 InvalidToken으로 변환된다`() {
        val request = PurchaseVerifyRequest(productId = "somniwave_premium", purchaseToken = "tok-3")
        `when`(subscriptionRepository.findByPurchaseToken("tok-3")).thenReturn(null)
        `when`(googlePlayBillingService.getSubscriptionPurchase("tok-3"))
            .thenThrow(RuntimeException("Google Play API 호출 실패"))

        assertThrows(BillingException.InvalidToken::class.java) {
            service.verifyAndGrant(userId = 1L, request = request)
        }
    }

    @Test
    fun `정상 구매는 구독 레코드를 저장하고 유저의 프리미엄 플래그를 켠다`() {
        val request = PurchaseVerifyRequest(productId = "somniwave_premium", purchaseToken = "tok-4")
        `when`(subscriptionRepository.findByPurchaseToken("tok-4")).thenReturn(null)
        `when`(googlePlayBillingService.getSubscriptionPurchase("tok-4"))
            .thenReturn(purchaseWithLineItem())
        `when`(subscriptionRepository.save(org.mockito.ArgumentMatchers.any(SubscriptionEntity::class.java)))
            .thenAnswer { it.arguments[0] }
        `when`(
            subscriptionRepository.findByUserIdAndStatusIn(
                org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.anyList(),
            )
        ).thenReturn(
                listOf(
                    SubscriptionEntity(
                        userId = 1L,
                        productId = "somniwave_premium",
                        purchaseToken = "tok-4",
                        status = SubscriptionStatusType.ACTIVE,
                    )
                )
            )
        val user = UserEntity(userId = 1L, nickname = "tester", isPremium = false)
        `when`(userRepository.findById(1L)).thenReturn(Optional.of(user))

        val response = service.verifyAndGrant(userId = 1L, request = request)

        assertEquals(true, response.isPremium)
        assertEquals("somniwave_premium", response.productId)
        assertEquals(true, user.isPremium)
    }

    @Test
    fun `활성 구독이 없으면 프리미엄이 아니라고 답한다`() {
        `when`(
            subscriptionRepository.findByUserIdAndStatusIn(
                org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.anyList(),
            )
        ).thenReturn(emptyList())

        val response = service.currentStatus(1L)

        assertFalse(response.isPremium)
    }

    private fun stubSubscriptions(vararg subs: SubscriptionEntity) {
        `when`(
            subscriptionRepository.findByUserIdAndStatusIn(
                org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.anyList(),
            )
        ).thenAnswer { invocation ->
            @Suppress("UNCHECKED_CAST")
            val statuses = invocation.arguments[1] as List<SubscriptionStatusType>
            subs.filter { it.status in statuses }
        }
    }

    private fun sub(status: SubscriptionStatusType, expiry: LocalDateTime?) = SubscriptionEntity(
        userId = 1L,
        productId = "somniwave_premium",
        purchaseToken = "tok-$status",
        status = status,
    ).apply { expiryTime = expiry }

    @Test
    fun `해지 예약(CANCELED)은 만료 시각 전까지 프리미엄을 유지한다`() {
        stubSubscriptions(sub(SubscriptionStatusType.CANCELED, LocalDateTime.now().plusDays(3)))

        assertEquals(true, service.currentStatus(1L).isPremium)
    }

    @Test
    fun `해지 예약(CANCELED)은 만료 시각이 지나면 프리미엄이 아니다`() {
        stubSubscriptions(sub(SubscriptionStatusType.CANCELED, LocalDateTime.now().minusMinutes(1)))

        assertFalse(service.currentStatus(1L).isPremium)
    }

    @Test
    fun `계정 보류(ON_HOLD)는 만료 전이라도 프리미엄이 아니다`() {
        stubSubscriptions(sub(SubscriptionStatusType.ON_HOLD, LocalDateTime.now().plusDays(10)))

        assertFalse(service.currentStatus(1L).isPremium)
    }

    @Test
    fun `만료 시각이 지난 ACTIVE 기록은 RTDN 을 놓쳤어도 프리미엄을 주지 않는다`() {
        stubSubscriptions(sub(SubscriptionStatusType.ACTIVE, LocalDateTime.now().minusDays(1)))

        assertFalse(service.currentStatus(1L).isPremium)
    }

    @Test
    fun `유예 기간(IN_GRACE_PERIOD)에는 프리미엄을 유지한다`() {
        stubSubscriptions(sub(SubscriptionStatusType.IN_GRACE_PERIOD, LocalDateTime.now().plusDays(2)))

        assertEquals(true, service.currentStatus(1L).isPremium)
    }

    @Test
    fun `로그용 토큰 마스킹은 앞 8자와 길이만 남긴다`() {
        assertEquals("abcdefgh…(12)", maskToken("abcdefghijkl"))
        assertEquals("-", maskToken(null))
    }

    // ── 요금제 분기(얼리버드) ─────────────────────────────────────────────

    private val cutoff = Instant.parse("2027-11-01T00:00:00Z")

    private fun serviceWithCutoff(cutoffAt: Instant?) = SubscriptionService(
        googlePlayBillingService,
        subscriptionRepository,
        userRepository,
        PricingProperties(legacyCutoffAt = cutoffAt),
    )

    private fun userCreatedAt(instant: Instant) = UserEntity(
        userId = 1L,
        nickname = "tester",
        createdAt = LocalDateTime.ofInstant(instant, ZoneId.systemDefault()),
    )

    @Test
    fun `전환 시각이 없으면 게스트도 얼리버드가 열려 있고 구가를 본다`() {
        val response = serviceWithCutoff(null).publicPricingTier(now = cutoff)

        assertEquals(true, response.legacyEligible)
        assertEquals(true, response.earlyBirdOpen)
        assertEquals(null, response.legacyCutoffAt)
    }

    @Test
    fun `전환 전 게스트는 얼리버드가 열려 있고 마감 시각을 함께 받는다`() {
        val response = serviceWithCutoff(cutoff).publicPricingTier(now = cutoff.minusSeconds(60))

        assertEquals(true, response.legacyEligible)
        assertEquals(true, response.earlyBirdOpen)
        assertEquals("2027-11-01T00:00:00Z", response.legacyCutoffAt)
    }

    @Test
    fun `전환 뒤 게스트는 신가를 본다`() {
        val response = serviceWithCutoff(cutoff).publicPricingTier(now = cutoff.plusSeconds(60))

        assertFalse(response.legacyEligible)
        assertFalse(response.earlyBirdOpen)
    }

    @Test
    fun `전환 전에 가입한 회원은 전환 뒤에도 구가를 유지한다`() {
        `when`(userRepository.findById(1L))
            .thenReturn(Optional.of(userCreatedAt(cutoff.minusSeconds(3600))))

        val response = serviceWithCutoff(cutoff).pricingTier(1L, now = cutoff.plusSeconds(3600))

        assertEquals(true, response.legacyEligible)
        assertFalse(response.earlyBirdOpen)
    }

    @Test
    fun `전환 뒤에 가입한 회원은 신가를 본다`() {
        `when`(userRepository.findById(1L))
            .thenReturn(Optional.of(userCreatedAt(cutoff.plusSeconds(3600))))

        val response = serviceWithCutoff(cutoff).pricingTier(1L, now = cutoff.plusSeconds(7200))

        assertFalse(response.legacyEligible)
    }
}
