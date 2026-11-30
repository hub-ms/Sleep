package com.soundsleeper.app.config

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 스토어 심사 전용 테스트 계정. 심사관은 소셜 계정 없이 이메일·비밀번호로 앱에 들어온다.
 *
 * [email] 과 [passwordBcrypt] 가 둘 다 설정돼야 켜진다. 하나라도 비어 있으면 `/auth/reviewer` 는
 * 404 로 응답해 엔드포인트가 없는 것처럼 보인다. 비밀번호는 평문이 아니라 BCrypt 해시로만 둔다
 * (예: `htpasswd -bnBC 10 "" '<비밀번호>' | tr -d ':\n'`).
 *
 * @property grantPremium true 면 이 계정은 결제 없이 프리미엄으로 취급한다(심사관이 유료 기능을 확인할 수 있게).
 */
@ConfigurationProperties(prefix = "app.reviewer")
data class ReviewerProperties(
    val email: String = "",
    val passwordBcrypt: String = "",
    val grantPremium: Boolean = true,
) {
    val enabled: Boolean get() = email.isNotBlank() && passwordBcrypt.isNotBlank()

    /** [candidate] 가 심사 계정 이메일인지(대소문자·앞뒤 공백 무시). 비활성이면 항상 false. */
    fun isReviewerEmail(candidate: String?): Boolean =
        enabled && candidate != null && candidate.trim().equals(email.trim(), ignoreCase = true)
}
