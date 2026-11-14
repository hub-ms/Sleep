package com.soundsleeper.app.platform

/**
 * OS 계정 선택기가 돌려준 계정.
 *
 * [idToken] 은 구글이 서명한 것이라 **서버가 주소 소유를 직접 검증할 수 있다.** 예전에는
 * 주소 문자열만 꺼내 쓰고 토큰은 버렸고, 그래서 "이 주소가 정말 이 사람 것인가"를 증명하려면
 * 인증 메일을 한 번 더 보내야 했다. 토큰을 들고 있으면 그 왕복이 통째로 사라진다.
 */
expect class SocialAuthManager {

    suspend fun getGoogleToken(silent: Boolean = false): String?
    suspend fun getKakaoToken(): String?
    suspend fun getAppleToken(): String?
    suspend fun logout()
}
