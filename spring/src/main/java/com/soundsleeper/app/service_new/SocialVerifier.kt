package com.soundsleeper.app.service_new

import com.soundsleeper.app.dto_new.SocialLoginInfo

/** 소셜 로그인 토큰 검증기. provider마다 구현이 하나씩 있다. */
interface SocialVerifier {
    /** 토큰을 검증하고 사용자 식별 정보를 돌려준다. 무효한 토큰이면 예외를 던진다. */
    fun verify(accessToken: String): SocialLoginInfo
}