package com.soundsleeper.app.dto_new.mapper

import com.soundsleeper.app.entity_new.AuthInfoEntity
import com.soundsleeper.app.entity_new.UserEntity
import com.soundsleeper.app.enum_.AuthProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

/** 엔티티 → 응답 DTO 변환(날짜 변환, 지어낸 이메일 숨김, 인증 응답 조립). */
class UserMapperTest {

    private fun user(email: String?) = UserEntity(
        userId = 3L,
        nickname = "별빛",
        email = email,
        isPremium = true,
        createdAt = LocalDateTime.of(2026, 1, 2, 3, 4, 5),
        updatedAt = LocalDateTime.of(2026, 2, 3, 4, 5, 6),
        lastLoginAt = LocalDateTime.of(2026, 11, 22, 7, 30),
    )

    @Test
    fun `기본 필드와 날짜를 그대로 옮기고 연결 수단은 호출부가 준 값을 쓴다`() {
        val response = user("me@example.com").toResponse(setOf(AuthProvider.GOOGLE))

        assertEquals(3L, response.userId)
        assertEquals("별빛", response.nickname)
        assertEquals("me@example.com", response.email)
        assertTrue(response.isPremium)
        assertEquals(setOf(AuthProvider.GOOGLE), response.connectedProviders)
        assertEquals(kotlinx.datetime.LocalDateTime(2026, 1, 2, 3, 4, 5), response.createdAt)
        assertEquals(kotlinx.datetime.LocalDateTime(2026, 11, 22, 7, 30), response.lastLoginAt)
    }

    @Test
    fun `예전에 지어 넣은 소셜 이메일은 내보내지 않는다`() {
        assertNull(user("123456@kakao.user").toResponse().email)
        assertNull(user("98765@GOOGLE.user").toResponse().email)
        assertEquals("123@kakao.com", user("123@kakao.com").toResponse().email)
    }

    @Test
    fun `인증 응답은 토큰·사용자·provider·신규 여부를 묶는다`() {
        val entity = user(null)
        val authInfo = AuthInfoEntity(authId = "kakao-1", provider = AuthProvider.KAKAO, user = entity)

        val response = authInfo.toResponse("a", "r", entity.toResponse(), isNewUser = true)

        assertEquals("a", response.accessToken)
        assertEquals("r", response.refreshToken)
        assertEquals("kakao-1", response.authId)
        assertEquals(AuthProvider.KAKAO, response.provider)
        assertTrue(response.isNewUser)
        assertEquals(3L, response.user.userId)
    }
}
