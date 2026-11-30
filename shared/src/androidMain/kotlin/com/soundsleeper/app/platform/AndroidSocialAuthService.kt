@file:OptIn(InternalVoyagerApi::class)

package com.soundsleeper.app.platform

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.auth_social_cancelled
import com.soundsleeper.app.resources.auth_social_failed
import com.soundsleeper.app.resources.auth_social_no_google_account
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.jetbrains.compose.resources.getString
import kotlin.time.ExperimentalTime

/**
 * [SocialAuthManager]로 provider별 소셜 토큰을 받아 Result로 감싸는 [SocialAuthService].
 *
 * 🐛 버그 수정: SocialAuthManager.getGoogleToken은 취소 외 실패를 그대로 던지는데, 계정 연결
 * 경로(AuthViewModel.connectSocial)는 이 호출을 runCatching 없이 modelScope.launch 안에서 부르기
 * 때문에 Credential Manager 예외(구글 계정 없음, 클라이언트 ID 불일치 등)가 곧바로 앱 크래시로
 * 이어졌다. 여기서 모든 실패를 Result.failure(사용자용 메시지)로 바꿔, 어느 호출 경로든 던지지 않게 한다.
 */
@UnstableApi
@ExperimentalTime
@ExperimentalMaterial3Api
@ExperimentalCoroutinesApi
@ExperimentalSettingsApi
class AndroidSocialAuthService(
    private val socialAuthManager: SocialAuthManager
) : SocialAuthService {
    override suspend fun getSocialToken(provider: AuthProvider, silent: Boolean): Result<String> {
        val token = try {
            when (provider) {
                AuthProvider.GOOGLE -> socialAuthManager.getGoogleToken(silent)
                AuthProvider.KAKAO -> socialAuthManager.getKakaoToken()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Napier.e("소셜 토큰 획득 실패($provider): ${e.message}", e)
            return Result.failure(SocialAuthException(userMessageFor(e), e))
        }
        return if (token != null) {
            Result.success(token)
        } else {
            Result.failure(SocialAuthException(getString(Res.string.auth_social_cancelled), null, cancelled = true))
        }
    }

    private suspend fun userMessageFor(error: Throwable): String = when (error) {
        is NoCredentialException -> getString(Res.string.auth_social_no_google_account)
        is GetCredentialException -> getString(Res.string.auth_social_failed)
        else -> getString(Res.string.auth_social_failed)
    }

}

