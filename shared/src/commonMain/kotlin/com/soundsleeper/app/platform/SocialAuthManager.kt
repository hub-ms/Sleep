package com.soundsleeper.app.platform

/**
 * OS 계정 선택기가 돌려준 계정.
 *
 * [idToken] 은 구글이 서명한 것이라 **서버가 주소 소유를 직접 검증할 수 있다.** 예전에는
 * 주소 문자열만 꺼내 쓰고 토큰은 버렸고, 그래서 "이 주소가 정말 이 사람 것인가"를 증명하려면
 * 인증 메일을 한 번 더 보내야 했다. 토큰을 들고 있으면 그 왕복이 통째로 사라진다.
 */
expect class SocialAuthManager {

    /** 구글 계정 선택기로 ID 토큰을 받는다. [silent]면 화면 없이 이전 계정으로만 시도한다. 취소·실패 시 null. */
    suspend fun getGoogleToken(silent: Boolean = false): String?
    /** 카카오톡(없으면 카카오 계정) 로그인으로 access 토큰을 받는다. 취소·실패 시 null. */
    suspend fun getKakaoToken(): String?
    /** 카카오 SDK 로그인 상태를 지운다(구글은 저장된 상태가 없다). */
    suspend fun logout()
}
