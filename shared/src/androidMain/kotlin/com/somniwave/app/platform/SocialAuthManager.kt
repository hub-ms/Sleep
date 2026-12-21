package com.somniwave.app.platform

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.kakao.sdk.auth.AuthApiClient
import com.kakao.sdk.user.UserApiClient
import com.russhwolf.settings.ExperimentalSettingsApi
import com.somniwave.app.MainActivity
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime

/** 구글(Credential Manager)·카카오 SDK 로그인 창구. */
@UnstableApi
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalSettingsApi
@ExperimentalCoroutinesApi
@InternalVoyagerApi
actual class SocialAuthManager(
    private val context: Context,
    private val googleOAuthClientId: String,
) {
    // 🐛 버그 수정: 실패를 전부 runCatching{}.getOrNull()로 삼켜서, 구글 로그인을 눌러도
    // 로그 한 줄 없이 "아무 반응 없음"으로 보였다(카카오 경로는 Napier 로깅 + 예외 전파를
    // 한다). 사용자가 취소한 경우만 조용히 null을 반환하고, 그 외 실패는 로그를 남기고
    // 그대로 던져 AuthRepositoryImpl.loginWithGoogle이 실제 실패 사유를 사용자에게 보여줄
    // 수 있게 한다.
    actual suspend fun getGoogleToken(silent: Boolean): String? = runCatching {
        val activity = context.findActivity()
            ?: throw IllegalArgumentException("Activity context is required")

        withContext(Dispatchers.Main.immediate) {
            val credentialManager = CredentialManager.create(activity)

            // 자동 로그인(silent)은 이미 허락한 계정만 조용히 고르는 GetGoogleIdOption, 버튼 로그인은
            // "Google로 로그인" 계정 선택 창(GetSignInWithGoogleOption) 하나만 쓴다. 둘을 한 요청에 섞으면
            // 기기에 따라 NoCredentialException 으로 끝나거나 엉뚱한 창이 떴다.
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(
                    if (silent) {
                        GetGoogleIdOption.Builder()
                            .setServerClientId(googleOAuthClientId)
                            .setFilterByAuthorizedAccounts(true)
                            .setAutoSelectEnabled(true)
                            .build()
                    } else {
                        GetSignInWithGoogleOption.Builder(serverClientId = googleOAuthClientId).build()
                    }
                )
                .build()

            // Play 서비스 응답 지연 시 무한 로딩 방지. 버튼 로그인은 사용자가 계정을 고르는 시간이 있어 넉넉히 둔다
            // (예전 10초는 계정 선택 중에 요청을 끊어 "아무 반응 없음"으로 보였다).
            val timeout = if (silent) 10_000L.milliseconds else 120_000L.milliseconds
            val result = kotlinx.coroutines.withTimeoutOrNull(timeout) {
                credentialManager.getCredential(activity, request)
            } ?: throw IllegalStateException("구글 로그인 응답이 없어요. 잠시 후 다시 시도해 주세요.")
            GoogleIdTokenCredential.createFrom(result.credential.data).idToken
        }
    }.fold(
        onSuccess = { it },
        onFailure = { error ->
            if (error is GetCredentialCancellationException) {
                Napier.d("구글 로그인 취소")
                null
            } else if (error is SecurityException || error.message?.contains("Unknown calling package name") == true) {
                Napier.e("구글 로그인 보안 예외: 패키지명 또는 서명 인증서(SHA-1)가 Google Cloud/Firebase 콘솔에 등록되어 있지 않습니다. (${error.message})", error)
                throw IllegalStateException("구글 로그인 설정 오류: 앱 서명 인증서(SHA-1)와 패키지명이 Google Cloud Console에 등록되어 있는지 확인하세요.", error)
            } else {
                Napier.e("구글 로그인 실패 (${error::class.simpleName}): ${error.message}", error)
                throw error
            }
        }
    )
    /** 카카오톡 로그인을 먼저 시도하고, 안 되면 카카오 계정 로그인으로 넘어간다. 이메일 동의가 없으면 추가 동의를 한 번 요청한다. */
    actual suspend fun getKakaoToken(): String? = suspendCancellableCoroutine { cont ->
        Napier.d("getKakaoToken")

        // 1. 이미 기존에 발급 받아 저장된 토큰이 있는지 확인
        if (AuthApiClient.instance.hasToken()) {
            UserApiClient.instance.accessTokenInfo { tokenInfo, error ->
                if (error == null && tokenInfo != null) {
                    // 토큰이 유효함 -> 카카오 SDK 저장소에서 토큰 직접 추출 후 즉시 반환
                    val existingToken = com.kakao.sdk.auth.TokenManagerProvider.instance.manager.getToken()?.accessToken
                    if (existingToken != null) {
                        Napier.d("기존 유효한 카카오 토큰 사용")
                        cont.resume(existingToken)
                        return@accessTokenInfo
                    }
                }
                // 토큰이 만료되었거나 에러 발생 시 아래의 재로그인 프로세스로 진행
                performKakaoLogin(cont)
            }
        } else {
            performKakaoLogin(cont)
        }
    }

    /** 카카오톡 설치 여부에 따라 앱 로그인 또는 계정 로그인을 실행해 [cont]를 재개한다. */
    private fun performKakaoLogin(cont: CancellableContinuation<String?>) {
        val activity = context.findActivity() ?: return cont.resume(null)

        val loginWithAccount = {
            UserApiClient.instance.loginWithKakaoAccount(activity) { token, error ->
                if (error != null) {
                    cont.resumeWithException(error)
                } else {
                    ensureEmailScope(activity, token?.accessToken, cont)
                }
            }
        }

        if (UserApiClient.instance.isKakaoTalkLoginAvailable(activity)) {
            UserApiClient.instance.loginWithKakaoTalk(activity) { token, error ->
                if (error != null) {
                    if (error is com.kakao.sdk.common.model.ClientError &&
                        error.reason == com.kakao.sdk.common.model.ClientErrorCause.Cancelled) {
                        cont.resumeWithException(error)
                    } else {
                        loginWithAccount()
                    }
                } else {
                    ensureEmailScope(activity, token?.accessToken, cont)
                }
            }
        } else {
            loginWithAccount()
        }
    }

    /**
     * 이메일 동의를 아직 받지 않았으면 추가 동의를 한 번 요청한다.
     *
     * 카카오는 동의받지 않은 항목을 아예 내려주지 않는다. 예전에는 요청조차 하지 않아 서버가
     * 받을 이메일이 없었고, 그래서 "{id}@kakao.user" 같은 가짜 주소를 지어내 저장했다.
     *
     * 주의: 이 요청만으로 항상 이메일을 받을 수 있는 건 아니다. 카카오 개발자 콘솔에서
     * account_email 동의 항목이 켜져 있어야 하고 비즈니스 앱 심사가 필요하다. 사용자가 동의를
     * 거부할 수도 있다. 어느 경우든 이메일 없이 로그인은 정상 진행되어야 하므로, 실패해도
     * 원래 토큰으로 그대로 이어간다.
     */
    private fun ensureEmailScope(
        activity: Activity,
        accessToken: String?,
        cont: CancellableContinuation<String?>,
    ) {
        if (accessToken == null) {
            cont.resume(null)
            return
        }

        UserApiClient.instance.me { user, error ->
            val needsEmail = error == null && user?.kakaoAccount?.emailNeedsAgreement == true
            if (!needsEmail) {
                cont.resume(accessToken)
                return@me
            }

            UserApiClient.instance.loginWithNewScopes(
                activity,
                listOf(KAKAO_EMAIL_SCOPE)
            ) { newToken, scopeError ->
                if (scopeError != null) {
                    // 동의 거부나 심사 미완료. 이메일 없이 그대로 진행한다.
                    Napier.d("카카오 이메일 추가 동의 실패: ${scopeError.message}")
                    cont.resume(accessToken)
                } else {
                    cont.resume(newToken?.accessToken ?: accessToken)
                }
            }
        }
    }

    /** 카카오 SDK 로그아웃. 실패해도 로그만 남기고 끝낸다. */
    actual suspend fun logout() = suspendCancellableCoroutine { cont ->
        UserApiClient.instance.logout { error ->
            if (error != null) {
                Napier.e("카카오 로그아웃 실패: ${error.message}")
            }
            cont.resume(Unit)
        }
    }

    /**
     * 탈퇴 시 소셜 연결 해제. 카카오: 토큰이 있으면 unlink(카카오 계정 > 연결된 서비스에서 빠진다).
     * 구글: Credential Manager 의 로그인 상태를 지워 다음 자동 로그인이 이 계정을 고르지 않게 한다.
     * 둘 다 실패해도 로그만 남긴다.
     */
    actual suspend fun unlinkForWithdrawal() {
        if (runCatching { AuthApiClient.instance.hasToken() }.getOrDefault(false)) {
            suspendCancellableCoroutine { cont ->
                UserApiClient.instance.unlink { error ->
                    if (error != null) Napier.e("카카오 연결 해제 실패: ${error.message}")
                    else Napier.i("카카오 연결 해제 완료")
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }.onFailure { Napier.w("구글 로그인 상태 삭제 실패: ${it.message}") }
    }

    /** ContextWrapper를 풀어 Activity를 찾는다(로그인 화면을 띄우려면 Activity가 필요하다). */
    private fun Context.findActivity(): Activity? {
        var context = this
        while (context is ContextWrapper) {
            if (context is Activity) return context
            context = context.baseContext
        }
        return MainActivity.instance?.get()
    }

    private companion object {
        /** 카카오 이메일 동의 항목 이름. 콘솔에서 활성화돼 있어야 실제로 받아올 수 있다. */
        const val KAKAO_EMAIL_SCOPE = "account_email"
    }
}
