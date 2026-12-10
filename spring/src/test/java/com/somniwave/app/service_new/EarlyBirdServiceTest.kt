package com.somniwave.app.service_new

import com.somniwave.app.config.PricingProperties
import com.somniwave.app.entity_new.EarlyBirdDeviceEntity
import com.somniwave.app.entity_new.UserEntity
import com.somniwave.app.repository_new.EarlyBirdDeviceJpaRepository
import com.somniwave.app.repository_new.SubscriptionJpaRepository
import com.somniwave.app.repository_new.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Optional

class EarlyBirdServiceTest {

    private val deviceRepository = mock(EarlyBirdDeviceJpaRepository::class.java)
    private val userRepository = mock(UserJpaRepository::class.java)
    private val subscriptionRepository = mock(SubscriptionJpaRepository::class.java)
    private val service = EarlyBirdService(deviceRepository, userRepository, subscriptionRepository, PricingProperties())

    private val hash = "a".repeat(64)
    private val start = Instant.parse("2026-12-15T00:00:00Z")
    private fun local(i: Instant) = LocalDateTime.ofInstant(i, ZoneId.systemDefault())

    private fun userStartedAt(i: Instant?) {
        `when`(userRepository.findById(1L))
            .thenReturn(Optional.of(UserEntity(userId = 1L, nickname = "t", earlyBirdStartedAt = i?.let(::local))))
    }

    @Test
    fun `기기 해시가 없으면 가입 시각부터 창이 열린다`() {
        val now = local(start)
        assertEquals(now, service.windowStartForSignup(null, now))
        verifyNoInteractions(deviceRepository)
    }

    @Test
    fun `같은 기기에서 다시 가입하면 기기의 첫 시작 시각을 잇는다`() {
        val firstSeen = local(start)
        `when`(deviceRepository.findById(hash)).thenReturn(Optional.of(EarlyBirdDeviceEntity(hash, firstSeen)))

        assertEquals(firstSeen, service.windowStartForSignup(hash, local(start.plusSeconds(3 * 86400))))
    }

    @Test
    fun `형식이 틀린 기기 해시는 무시하고 가입 시각을 쓴다`() {
        val now = local(start)
        assertEquals(now, service.windowStartForSignup("not-a-hash", now))
    }

    @Test
    fun `창 안이면 자격이 있고 마감 시각을 돌려준다`() {
        userStartedAt(start)
        val r = service.statusForUser(1L, now = start.plusSeconds(365L * 86400 - 60))

        assertTrue(r.eligible)
        assertEquals("2027-12-15T00:00:00Z", r.endsAt)
    }

    @Test
    fun `1년이 지나면 자격이 없다`() {
        userStartedAt(start)
        assertFalse(service.statusForUser(1L, now = start.plusSeconds(365L * 86400 + 60)).eligible)
    }

    @Test
    fun `한 번이라도 구독한 계정은 창 안이어도 자격이 없다`() {
        userStartedAt(start)
        `when`(subscriptionRepository.existsByUserId(1L)).thenReturn(true)
        assertFalse(service.statusForUser(1L, now = start.plusSeconds(60)).eligible)
    }

    @Test
    fun `창 시작 시각이 없는 기존 가입자는 대상이 아니다`() {
        userStartedAt(null)
        val r = service.statusForUser(1L, now = start)
        assertFalse(r.eligible)
        assertEquals(null, r.endsAt)
    }

    @Test
    fun `게스트는 기기의 첫 시작 시각 기준으로 판정한다(재설치해도 다시 열리지 않음)`() {
        `when`(deviceRepository.findById(hash)).thenReturn(Optional.of(EarlyBirdDeviceEntity(hash, local(start))))

        assertTrue(service.statusForGuest(hash, now = start.plusSeconds(3600)).eligible)
        assertFalse(service.statusForGuest(hash, now = start.plusSeconds(366L * 86400)).eligible)
    }

    private val endedService = EarlyBirdService(
        deviceRepository, userRepository, subscriptionRepository, PricingProperties(earlyBirdEnabled = false),
    )

    @Test
    fun `얼리버드를 끝내면 창 안이어도 자격이 없다`() {
        userStartedAt(start)
        assertFalse(endedService.statusForUser(1L, now = start.plusSeconds(3600)).eligible)
        assertFalse(endedService.wasWindowOpenAt(1L, start.plusSeconds(3600)))
    }

    @Test
    fun `얼리버드를 끝내면 게스트 기기 해시를 새로 저장하지 않는다`() {
        assertFalse(endedService.statusForGuest(hash, now = start).eligible)
        assertEquals(local(start), endedService.windowStartForSignup(hash, local(start)))
        verifyNoInteractions(deviceRepository)
    }
}
