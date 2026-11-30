package com.soundsleeper.app.data.local.mapper

import com.soundsleeper.app.data.local.UserEntity
import com.soundsleeper.app.domain.model.User


/** 캐시 행을 도메인 사용자로 바꾼다. */
fun UserEntity.toUserDomain() = User(
    userId = userId,
    email = email,
    nickname = nickname,
    isPremium = isPremium,
    isActive = isActive,
    lastLoginAt = lastLoginAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
/** 도메인 사용자를 캐시 행으로 바꾼다. */
fun User.toUserEntity() = UserEntity(
    userId = userId,
    email = email,
    nickname = nickname,
    isPremium = isPremium,
    isActive = isActive,
    lastLoginAt = lastLoginAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)


