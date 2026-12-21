package com.somniwave.app.service_new

import com.somniwave.app.entity_new.UserEntity
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.repository_new.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Optional

/** 닉네임 변경 규칙(길이·쿨다운·중복)과 계정 조회·프리미엄 판정. */
class UserServiceTest {

    private val userRepository = mock(UserJpaRepository::class.java)
    private val authService = mock(AuthService::class.java)
    private val subscriptionService = mock(SubscriptionService::class.java)
    private val now = LocalDateTime.of(2026, 11, 22, 12, 0)
    private val clock = Clock.fixed(now.toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
    private val service = UserService(
        userRepository, authService, subscriptionService, clock, MemberNumberAssigner(userRepository),
    )

    private fun user(nickname: String = "잠꾸러기", lastChange: LocalDateTime? = null, deleted: Boolean = false) =
        UserEntity(userId = 1L, nickname = nickname, nicknameUpdatedAt = lastChange, isDeleted = deleted).also {
            `when`(userRepository.findById(1L)).thenReturn(Optional.of(it))
            `when`(userRepository.save(it)).thenReturn(it)
            `when`(authService.connectedAuthMethods(it)).thenReturn(setOf(AuthProvider.KAKAO))
        }

    @Test
    fun `닉네임 앞뒤 공백을 지우고 저장하며 변경 시각을 남긴다`() {
        val entity = user()

        val response = service.updateNickname(1L, "  새벽별  ")

        assertEquals("새벽별", response.nickname)
        assertEquals("새벽별", entity.nickname)
        assertEquals(now, entity.nicknameUpdatedAt)
        assertEquals(setOf(AuthProvider.KAKAO), response.connectedProviders)
    }

    @Test
    fun `길이가 2~12자가 아니면 거절한다`() {
        user()

        assertThrows(IllegalArgumentException::class.java) { service.updateNickname(1L, "a") }
        assertThrows(IllegalArgumentException::class.java) { service.updateNickname(1L, "열세글자가넘는아주긴닉네임") }
        verify(userRepository, never()).save(any())
    }

    @Test
    fun `30일 쿨다운 안에는 다시 바꿀 수 없고 지나면 바꿀 수 있다`() {
        user(lastChange = now.minusDays(29))
        assertThrows(IllegalStateException::class.java) { service.updateNickname(1L, "새이름") }

        user(lastChange = now.minusDays(30))
        assertEquals("새이름", service.updateNickname(1L, "새이름").nickname)
    }

    @Test
    fun `다른 사용자가 쓰는 닉네임은 거절한다`() {
        user()
        `when`(userRepository.existsByNickname("인기이름")).thenReturn(true)

        assertThrows(IllegalStateException::class.java) { service.updateNickname(1L, "인기이름") }
    }

    @Test
    fun `지금과 같은 닉네임이면 저장하지 않고 쿨다운도 쓰지 않는다`() {
        val entity = user(nickname = "그대로", lastChange = now.minusDays(1))

        service.updateNickname(1L, "그대로")

        verify(userRepository, never()).save(any())
        assertEquals(now.minusDays(1), entity.nicknameUpdatedAt)
    }

    @Test
    fun `탈퇴 처리된 계정은 조회와 변경을 거절한다`() {
        user(deleted = true)

        assertThrows(IllegalStateException::class.java) { service.getUserInfo(1L) }
        assertThrows(IllegalStateException::class.java) { service.updateNickname(1L, "새이름") }
        verify(subscriptionService, never()).syncUserPremiumFlag(1L)
    }

    @Test
    fun `계정 조회 때 회원번호가 없으면 발급하고 있으면 그대로 둔다`() {
        val entity = user()
        val first = service.getUserInfo(1L).memberNumber
        assertTrue(com.somniwave.app.util.MemberNumberGenerator.isValid(first!!))
        assertEquals(first, entity.memberNumber)

        assertEquals(first, service.getUserInfo(1L).memberNumber)
        verify(userRepository, org.mockito.Mockito.times(1)).save(entity)
        verify(subscriptionService, org.mockito.Mockito.times(2)).syncUserPremiumFlag(1L)
    }
}
