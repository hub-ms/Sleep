package com.soundsleeper.app.platform

actual class SocialAuthManager {
    actual suspend fun getGoogleToken(silent: Boolean): String? = null
    actual suspend fun getKakaoToken(): String? = null
    actual suspend fun getAppleToken(): String? = null
    actual suspend fun logout() {

    }
}
