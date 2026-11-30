package com.soundsleeper.app.domain.model

import com.soundsleeper.app.enum_.AuthProvider
import kotlinx.datetime.LocalDateTime

/** 로그인한 사용자 정보. */
data class User(
    val userId: Long,
    val email: String?,
    val nickname: String,
    val isPremium: Boolean,
    val isActive: Boolean,
    val lastLoginAt: LocalDateTime?,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime?,
) {
    /** 지금 앱을 쓰는 사람이 게스트인지 회원인지. */
    sealed interface AuthInfo {
        /** 로그인하지 않은 사용자. */
        data object Guest : AuthInfo
        /** 로그인한 회원(이메일, 소셜 ID, 로그인 수단). */
        data class Member(
            val memberEmail: String?,
            val authId: String,
            val provider: AuthProvider
        ) : AuthInfo
    }
}