package com.somniwave.app.service_new

import com.google.api.services.androidpublisher.model.AutoRenewingPlan
import com.google.api.services.androidpublisher.model.OfferDetails
import com.google.api.services.androidpublisher.model.SubscriptionPurchaseLineItem
import com.google.api.services.androidpublisher.model.SubscriptionPurchaseV2
import com.somniwave.app.config.PricingProperties
import com.somniwave.app.data.remote.dto.request.PurchaseVerifyRequest
import com.somniwave.app.entity_new.SubscriptionEntity
import com.somniwave.app.entity_new.SubscriptionStatusType
import com.somniwave.app.entity_new.UserEntity
import com.somniwave.app.exception.BillingException
import com.somniwave.app.repository_new.EarlyBirdDeviceJpaRepository
import com.somniwave.app.repository_new.SubscriptionJpaRepository
import com.somniwave.app.repository_new.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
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
    private val deviceRepository = mock(EarlyBirdDeviceJpaRepository::class.java)
    private lateinit var service: SubscriptionService

    @BeforeEach
    fun setUp() {
        service = SubscriptionService(
            googlePlayBillingService,
            subscriptionRepository,
            userRepository,
            EarlyBirdService(deviceRepository, userRepository, subscriptionRepository, PricingProperties()),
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
    fun `탈퇴한 계정에 묶인 토큰은 새 계정으로 옮기고 두 계정의 프리미엄을 다시 계산한다`() {
        val request = PurchaseVerifyRequest(productId = "somniwave_premium", purchaseToken = "tok-w")
        val record = SubscriptionEntity(
            userId = 999L,
            productId = "somniwave_premium",
            purchaseToken = "tok-w",
            status = SubscriptionStatusType.ACTIVE,
        )
        `when`(subscriptionRepository.findByPurchaseToken("tok-w")).thenReturn(record)
        `when`(userRepository.findById(999L))
            .thenReturn(Optional.of(UserEntity(userId = 999L, nickname = "old", isPremium = true).apply { isDeleted = true }))
        val newUser = UserEntity(userId = 1L, nickname = "new", isPremium = false)
        `when`(userRepository.findById(1L)).thenReturn(Optional.of(newUser))
        `when`(googlePlayBillingService.getSubscriptionPurchase("tok-w")).thenReturn(purchaseWithLineItem())
        `when`(subscriptionRepository.save(org.mockito.ArgumentMatchers.any(SubscriptionEntity::class.java)))
            .thenAnswer { it.arguments[0] }
        `when`(
            subscriptionRepository.findByUserIdAndStatusIn(
                org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.anyList(),
            )
        ).thenAnswer { listOf(record) }

        val response = service.verifyAndGrant(userId = 1L, request = request)

        assertEquals(1L, record.userId)
        assertEquals(true, response.isPremium)
        assertEquals(true, newUser.isPremium)
    }

    @Test
    fun `다른 계정에 이미 귀속된 구매 토큰이면 TokenAlreadyBound를 던진다`() {
        val request = PurchaseVerifyRequest(productId = "somniwave_premium", purchaseToken = "tok-1")
        `when`(userRepository.findById(999L))
            .thenReturn(Optional.of(UserEntity(userId = 999L, nickname = "other", isPremium = true)))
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

    @Test
    fun `유효 구독과 user 프리미엄 값이 다르면 DB 값을 동기화한다`() {
        val user = UserEntity(userId = 1L, nickname = "tester", isPremium = false)
        `when`(userRepository.findById(1L)).thenReturn(Optional.of(user))
        stubSubscriptions(sub(SubscriptionStatusType.ACTIVE, LocalDateTime.now().plusDays(1)))
        `when`(userRepository.save(user)).thenReturn(user)

        service.syncUserPremiumFlag(1L)

        assertTrue(user.isPremium)
        verify(userRepository).save(user)
    }

    @Test
    fun `유효 구독이 없고 user가 프리미엄이면 DB 값을 해제한다`() {
        val user = UserEntity(userId = 1L, nickname = "tester", isPremium = true)
        `when`(userRepository.findById(1L)).thenReturn(Optional.of(user))
        stubSubscriptions()
        `when`(userRepository.save(user)).thenReturn(user)

        service.syncUserPremiumFlag(1L)

        assertFalse(user.isPremium)
        verify(userRepository).save(user)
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

    // ── 얼리버드 오퍼 이중 확인 ─────────────────────────────────────────────

    private val signup = Instant.parse("2026-12-15T00:00:00Z")

    private fun earlyBirdPurchase(startTime: Instant) = purchaseWithLineItem().apply {
        this.startTime = startTime.toString()
        lineItems.first().offerDetails = OfferDetails().apply { offerId = EARLY_BIRD_OFFER_ID }
    }

    private fun verifyEarlyBird(startTime: Instant): SubscriptionEntity {
        `when`(userRepository.findById(1L)).thenReturn(
            Optional.of(
                UserEntity(
                    userId = 1L,
                    nickname = "tester",
                    earlyBirdStartedAt = LocalDateTime.ofInstant(signup, ZoneId.systemDefault()),
                )
            )
        )
        `when`(googlePlayBillingService.getSubscriptionPurchase("tok-eb")).thenReturn(earlyBirdPurchase(startTime))
        val saved = ArgumentCaptor.forClass(SubscriptionEntity::class.java)
        service.verifyAndGrant(1L, PurchaseVerifyRequest(productId = "somniwave_premium", purchaseToken = "tok-eb"))
        verify(subscriptionRepository).save(saved.capture())
        return saved.value
    }

    @Test
    fun `창 안에서 산 얼리버드는 오퍼만 기록하고 위반이 아니다`() {
        val entity = verifyEarlyBird(signup.plusSeconds(364L * 86400))

        assertEquals(EARLY_BIRD_OFFER_ID, entity.offerId)
        assertFalse(entity.earlyBirdViolation)
    }

    @Test
    fun `창이 끝난 뒤 산 얼리버드는 위반으로 기록하되 권한은 준다`() {
        val entity = verifyEarlyBird(signup.plusSeconds(366L * 86400))

        assertTrue(entity.earlyBirdViolation)
        assertEquals(SubscriptionStatusType.ACTIVE, entity.status)
    }
}
