package com.soundsleeper.app.dto_new

import com.soundsleeper.app.enum_.AuthProvider


/** 카카오·구글 토큰을 검증해 얻은 사용자 식별 정보(소셜 ID, 이메일, provider). */
data class SocialLoginInfo(
    val email: String?,
    val nickname: String,
    val socialId: String,
    val provider: AuthProvider
)