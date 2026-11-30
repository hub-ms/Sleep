package com.soundsleeper.app.platform

import com.soundsleeper.app.enum_.AuthProvider

/** provider에 맞는 소셜 SDK로 토큰을 받는 창구(ViewModel이 플랫폼 SDK를 몰라도 되게 한다). */
interface SocialAuthService {
    /** [provider]의 소셜 토큰. 사용자가 취소했거나 실패하면 Result.failure. */
    suspend fun getSocialToken(provider: AuthProvider, silent: Boolean = false): Result<String>
}
/**
 * 소셜 토큰 획득 실패. [message]는 그대로 사용자에게 보여줘도 되는 문구다.
 * [cancelled]가 true면 사용자가 직접 취소한 것이라 안내를 띄우지 않는다.
 */
class SocialAuthException(
    message: String,
    cause: Throwable? = null,
    val cancelled: Boolean = false,
) : Exception(message, cause)
