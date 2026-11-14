package com.soundsleeper.app.service_new

import com.soundsleeper.app.dto_new.mapper.toResponse
import com.soundsleeper.app.entity_new.UserEntity
import com.soundsleeper.app.repository_new.UserJpaRepository
import com.soundsleeper.app.data.remote.dto.response.UserResponse
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class UserService(
    private val userJpaRepository: UserJpaRepository,
    private val authService: AuthService,
) {
    fun getUserInfo(userId: Long): UserResponse {
        val user = findActiveUser(userId)
        return user.toResponse(authService.connectedAuthMethods(user))
    }

    /** 유저가 없거나 조회에 실패하면 무료로 간주한다(LLM 등급 분기처럼 실패 시 더 싼 쪽으로 fallback). */
    fun isPremium(userId: Long): Boolean =
        userJpaRepository.findById(userId).map { it.isPremium }.orElse(false)
    private fun findActiveUser(userId: Long): UserEntity {
        val user = userJpaRepository.findById(userId)
            .orElseThrow { IllegalArgumentException("유저를 찾을 수 없습니다: $userId") }
        check(!user.isDeleted) { "탈퇴 처리된 계정입니다." }
        return user
    }
}