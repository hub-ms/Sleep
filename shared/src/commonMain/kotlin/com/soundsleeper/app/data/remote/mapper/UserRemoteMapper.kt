package com.soundsleeper.app.data.remote.mapper

import com.soundsleeper.app.data.remote.dto.response.UserResponse
import com.soundsleeper.app.domain.model.User

/** 계정 응답을 도메인 사용자로 바꾼다(연결 수단은 따로 조회하므로 버린다). */
fun UserResponse.responseToUser() = User(
    userId = userId,
    email = email,
    nickname = nickname,
    isPremium = isPremium,
    isActive = isActive,
    lastLoginAt = lastLoginAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
