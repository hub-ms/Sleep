package com.somniwave.app.data.remote.mapper

import com.somniwave.app.data.remote.dto.response.EarlyBirdResponse
import com.somniwave.app.data.remote.dto.response.SubscriptionResponse
import com.somniwave.app.data.remote.dto.response.UserResponse
import com.somniwave.app.domain.model.BillingPurchaseResult
import com.somniwave.app.domain.model.BillingPurchaseState
import com.somniwave.app.testing.TestModels
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 서버 DTO ↔ 도메인 변환이 필드를 빠뜨리거나 뒤바꾸지 않는지 검증한다. */
class RemoteMapperTest {

    @Test
    fun `세션 백업 요청은 단계별 시간과 최신 판단용 updatedAt, 평균 소음을 담는다`() {
        val session = TestModels.session(lightMinutes = 200.0, deepMinutes = 70.0, remMinutes = 55.0, awakeMinutes = 9.0, noiseAvg = 41.5f, createdAt = 777L)

        val request = session.toRequest()

        assertEquals(session.sessionId, request.sessionId)
        assertEquals(session.date, request.date)
        assertEquals(200.0, request.lightSleepMinutes)
        assertEquals(70.0, request.deepSleepMinutes)
        assertEquals(55.0, request.remSleepMinutes)
        assertEquals(9.0, request.awakeMinutes)
        assertEquals(session.sleepEfficiency, request.sleepEfficiency)
        assertEquals(777L, request.createdAt)
        assertEquals(777L, request.updatedAt, "서버 upsert 가 updatedAt 을 요구한다 — 빠지면 백업이 400으로 실패한다")
        assertEquals(41.5f, request.avgNoiseDb)
    }

    @Test
    fun `구독 응답은 도메인 상태로 그대로 옮겨진다`() {
        val status = SubscriptionResponse(true, "somniwave_premium", "ACTIVE", 99L, true).toDomain()

        assertTrue(status.isPremium)
        assertEquals("somniwave_premium", status.productId)
        assertEquals("ACTIVE", status.status)
        assertEquals(99L, status.expiryTimeMillis)
        assertTrue(status.willRenew)
    }

    @Test
    fun `얼리버드 응답은 자격이 있을 때만 창이 되고 서버 시각 차이를 보정값으로 남긴다`() {
        val offer = EarlyBirdResponse(
            eligible = true,
            endsAt = "2026-12-16T00:00:00Z",
            serverNow = "2026-12-15T00:00:00Z",
        ).toDomain(deviceNowMillis = 1_797_292_800_000L - 60_000L) // 기기 시계가 1분 느림

        assertEquals(1_797_379_200_000L, offer?.endsAtMillis)
        assertEquals(60_000L, offer?.clockOffsetMillis)
        assertEquals(null, EarlyBirdResponse(eligible = false, endsAt = "2026-12-16T00:00:00Z").toDomain(0L))
        assertEquals(null, EarlyBirdResponse(eligible = true, endsAt = "not-a-time").toDomain(0L))
    }

    @Test
    fun `얼리버드가 종료된 경우에만 만료 상태를 반환한다`() {
        val expired = EarlyBirdResponse(
            eligible = false,
            endsAt = "2026-12-14T00:00:00Z",
            serverNow = "2026-12-15T00:00:00Z",
        ).toStatus(deviceNowMillis = 1_797_292_800_000L)
        val stillOpen = EarlyBirdResponse(
            eligible = false,
            endsAt = "2026-12-16T00:00:00Z",
            serverNow = "2026-12-15T00:00:00Z",
        ).toStatus(deviceNowMillis = 1_797_292_800_000L)
        val missingServerTime = EarlyBirdResponse(
            eligible = false,
            endsAt = "2026-12-14T00:00:00Z",
        ).toStatus(deviceNowMillis = 1_797_292_800_000L)

        assertTrue(expired.expired)
        assertEquals(null, expired.offer)
        assertEquals(false, stillOpen.expired)
        assertEquals(false, missingServerTime.expired)
    }

    @Test
    fun `무료체험 자격은 창 유무와 관계없이 그대로 옮긴다`() {
        assertEquals(false, EarlyBirdResponse(trialEligible = false).toStatus(0L).trialEligible)
        assertEquals(
            false,
            EarlyBirdResponse(eligible = true, endsAt = "2027-12-15T00:00:00Z", trialEligible = false)
                .toStatus(0L).trialEligible,
        )
        assertTrue(EarlyBirdResponse().toStatus(0L).trialEligible)
    }

    @Test
    fun `구매 복원 요청은 구매마다 검증 요청 하나씩 만든다`() {
        val purchases = listOf(
            BillingPurchaseResult(productId = "p1", purchaseToken = "t1", state = BillingPurchaseState.PURCHASED, isAcknowledged = true),
            BillingPurchaseResult(productId = "p2", purchaseToken = "t2", state = BillingPurchaseState.PURCHASED, isAcknowledged = false),
        )

        val request = purchases.toRestorePurchasesRequest()

        assertEquals(listOf("t1", "t2"), request.purchases.map { it.purchaseToken })
        assertEquals("p2", request.purchases[1].productId)
    }

    @Test
    fun `사용자 응답은 도메인 사용자로 바뀐다`() {
        val created = LocalDateTime(2026, 3, 1, 9, 0)
        val user = UserResponse(userId = 5, email = null, nickname = "별빛", isPremium = true, createdAt = created).responseToUser()

        assertEquals(5L, user.userId)
        assertEquals("별빛", user.nickname)
        assertTrue(user.isPremium)
        assertEquals(created, user.createdAt)
    }
}
