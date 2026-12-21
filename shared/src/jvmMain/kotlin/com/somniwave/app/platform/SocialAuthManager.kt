package com.somniwave.app.platform

/** JVM에는 소셜 SDK가 없다. 토큰은 항상 null이다. */
actual class SocialAuthManager {
    /** 항상 null. */
    actual suspend fun getGoogleToken(silent: Boolean): String? = null
    /** 항상 null. */
    actual suspend fun getKakaoToken(): String? = null
    /** 아무것도 하지 않는다. */
    actual suspend fun logout() {

    }
    /** 아무것도 하지 않는다. */
    actual suspend fun unlinkForWithdrawal() {
    }
}
