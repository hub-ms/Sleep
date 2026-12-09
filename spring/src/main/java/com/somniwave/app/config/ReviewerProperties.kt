package com.somniwave.app.config

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 스토어 심사관 전용 로그인 설정(`app.reviewer`).
 *
 * - [loginEnabled]: 심사 제출 직전에만 true, 승인 후 false(`REVIEWER_LOGIN_ENABLED`).
 *   false 면 `/auth/reviewer` 는 404, 앱의 숨은 팝업도 뜨지 않고, 이미 발급한 심사 토큰도 인증되지 않는다.
 * - [allowedEmail]: 로그인할 수 있는 유일한 이메일(`REVIEWER_EMAIL`). 비밀번호는 서버도 앱도 갖지 않고
 *   Firebase Authentication 이 검증한다. Firebase 에서 계정을 사용 중지하면 로그인할 수 없다.
 * - [firebaseWebApiKey]: Identity Toolkit API 로만 제한한 서버 전용 키(`FIREBASE_WEB_API_KEY`, Secret Manager).
 */
@ConfigurationProperties(prefix = "app.reviewer")
data class ReviewerProperties(
    val loginEnabled: Boolean = false,
    val allowedEmail: String = "",
    val firebaseWebApiKey: String = "",
) {
    /** 세 값이 모두 갖춰지고 켜져 있을 때만 심사관 로그인을 연다. */
    fun isEnabled(): Boolean =
        loginEnabled && allowedEmail.isNotBlank() && firebaseWebApiKey.isNotBlank()

    /** 허용 이메일인지(대소문자·앞뒤 공백 무시). */
    fun isAllowedEmail(email: String): Boolean =
        allowedEmail.isNotBlank() && email.trim().equals(allowedEmail.trim(), ignoreCase = true)
}
