package com.soundsleeper.app.data.remote.api

import com.soundsleeper.app.data.remote.dto.request.*
import com.soundsleeper.app.data.remote.dto.response.*
import com.soundsleeper.app.enum_.AuthProvider
import io.github.aakira.napier.Napier
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.Json

/** 인증·계정 API 클라이언트(`/auth`, `/user`). 실패는 Result로, 서버가 준 사유는 전용 예외로 바꾼다. */
class AuthApi(
    private val client: HttpClient,
) {

    /**
     * @param restore 탈퇴 유예 기간이 남은 계정을 되살리며 로그인할지. 사용자가 복구에
     * 동의한 뒤에만 true 로 보낸다.
     */
    suspend fun socialLogin(
        provider: AuthProvider,
        accessToken: String,
        restore: Boolean = false,
    ): Result<AuthInfoResponse> = runCatching {
        Napier.i("API: socialLogin 시작 - provider=$provider")
        val response = client.post("auth/social/$provider") {
            contentType(ContentType.Application.Json)
            header("X-Social-Token", accessToken)
            if (restore) parameter("restore", "true")
        }
        val errorBody = runCatching { response.bodyAsText() }.getOrDefault("")
        if (response.status == HttpStatusCode.Gone || response.status.value >= 400) {
            val body = runCatching { Json.decodeFromString<WithdrawnAccountResponse>(errorBody) }.getOrNull()
            if (body != null || errorBody.contains("isRestorable") || errorBody.contains("restorableUntil") || errorBody.contains("탈퇴")) {
                throw WithdrawnAccountError(
                    message = body?.message ?: "탈퇴한 계정입니다.",
                    isRestorable = body?.isRestorable ?: true,
                    restorableUntil = body?.restorableUntil,
                )
            }
            if (response.status.value >= 400) {
                Napier.e("socialLogin API 에러 - Status: ${response.status}, Body: $errorBody")
                throw Exception("Social login failed: ${response.status} - $errorBody")
            }
        }
        response.body<AuthInfoResponse>().also { Napier.i("API: socialLogin 성공") }
    }.onFailure { Napier.e("API: socialLogin 예외 - ${it.message}", it) }

    /** `POST /auth/reviewer` — 스토어 심사 계정 이메일 로그인. */
    suspend fun reviewerLogin(request: ReviewerLoginRequest): Result<AuthInfoResponse> = runCatching {
        val response = client.post("auth/reviewer") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        when {
            response.status == HttpStatusCode.Unauthorized -> throw ReviewerLoginRejectedError(disabled = false)
            response.status == HttpStatusCode.NotFound -> throw ReviewerLoginRejectedError(disabled = true)
            response.status.value >= 400 -> throw Exception("Reviewer login failed: ${response.status}")
        }
        response.body<AuthInfoResponse>()
    }.onFailure { Napier.w("API: reviewerLogin 실패 - ${it::class.simpleName}") }

    /** `POST /auth/connect/social` — 로그인한 계정에 소셜 수단을 연결한다. */
    suspend fun connectSocial(request: SocialConnectRequest): Result<Unit> = runCatching {
        val response = client.post("auth/connect/social") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        val errorBody = runCatching { response.bodyAsText() }.getOrDefault("")
        if (response.status.value >= 400) {
            val body = runCatching { Json.decodeFromString<WithdrawnAccountResponse>(errorBody) }.getOrNull()
            if (body != null || errorBody.contains("isRestorable") || errorBody.contains("restorableUntil") || errorBody.contains("탈퇴")) {
                throw WithdrawnAccountError(
                    message = body?.message ?: "탈퇴한 계정입니다.",
                    isRestorable = body?.isRestorable ?: true,
                    restorableUntil = body?.restorableUntil,
                )
            }
            Napier.e("connectSocial 에러 - Status: ${response.status}, Body: $errorBody")
            throw Exception("Connect social failed: ${response.status} - $errorBody")
        }
    }.onFailure { Napier.e("connectSocial 예외: ${it.message}", it) }

    /** `POST /auth/logout` — 서버가 토큰을 블랙리스트에 올린다. */
    suspend fun logout(): Result<Unit> = runCatching {
        client.post("auth/logout")
        Unit
    }.onFailure { Napier.w("logout 예외: ${it.message}") } // 실패해도 로컬 정리는 Repository가 계속 진행

    /** `DELETE /auth/withdraw` — 회원 탈퇴(유예 기간 뒤 영구 삭제). */
    suspend fun withdraw(reason: String? = null): Result<Unit> = runCatching {
        val response = client.delete("auth/withdraw") {
            if (reason != null) parameter("reason", reason)
        }
        if (response.status.value >= 400) throw Exception("Withdraw failed: ${response.status}")
    }.onFailure { Napier.e("withdraw 예외: ${it.message}", it) }

    /** `POST /auth/refresh` — 새 토큰 쌍을 받는다. */
    suspend fun refreshToken(refreshToken: String): Result<AuthInfoResponse> = runCatching {
        val response = client.post("auth/refresh") {
            header(HttpHeaders.Authorization, "Bearer $refreshToken")
        }
        if (response.status.value >= 400) {
            // 응답 본문에 토큰이나 서버 내부 정보가 섞여 나올 수 있어 상태코드만 남긴다.
            Napier.e("refreshToken 에러 - Status: ${response.status}")
            throw Exception("Refresh token failed: ${response.status}")
        }
        response.body<AuthInfoResponse>()
    }.onFailure { Napier.e("refreshToken 예외: ${it.message}", it) }

    /**
     * GET /user/info — 서버가 가진 계정 정보. connectedProviders 를 받을 수 있는 유일한 창구다.
     *
     * 예전에는 서버에 엔드포인트가 있는데도 앱에 호출부가 없어서, 계정 화면은 "지금 로그인한
     * 수단"만 알고 있었다.
     */
    suspend fun getUserInfo(): Result<UserResponse> = runCatching {
        val response = client.get("user/info")
        if (response.status.value >= 400) {
            val status = response.status
            if (status == HttpStatusCode.Unauthorized) {
                Napier.w("getUserInfo 인증 만료/미인증 - Status: $status")
            } else {
                Napier.e("getUserInfo 에러 - Status: $status")
            }
            throw Exception("getUserInfo failed: $status")
        }
        response.body<UserResponse>()
    }.onFailure { Napier.w("getUserInfo 예외: ${it.message}") }
    /**
     * PATCH /user/nickname — 닉네임을 바꾸고 바뀐 계정 정보를 받는다.
     * 400/409는 서버 문구를 담은 [NicknameRejectedError]로, 그 밖의 실패는 일반 예외로 바꾼다.
     */
    suspend fun updateNickname(nickname: String): Result<UserResponse> = runCatching {
        val response = client.patch("user/nickname") {
            contentType(ContentType.Application.Json)
            setBody(NicknameUpdateRequest(nickname))
        }
        when {
            response.status.isSuccess() -> response.body<UserResponse>()
            response.status == HttpStatusCode.BadRequest || response.status == HttpStatusCode.Conflict ->
                throw NicknameRejectedError(response.bodyAsText())
            else -> throw ApiHttpException(response.status.value, "updateNickname failed: ${response.status}")
        }
    }.onFailure { Napier.w("updateNickname 실패: ${it.message}") }

    /**
     * 클라이언트에 expectSuccess가 꺼져 있어 409도 예외 없이 돌아온다. 그대로 두면 호출부가
     * Result.success로 받아 해제되지 않은 provider를 UI에서 지워버리므로 여기서 상태를 해석한다.
     */
    private suspend fun HttpResponse.orThrowDisconnectFailure(what: String): HttpResponse {
        if (status == HttpStatusCode.Conflict) {
            throw LastAuthMethodError(bodyAsText().ifBlank { "마지막 로그인 수단은 해제할 수 없습니다." })
        }
        if (!status.isSuccess()) {
            val errorBody = bodyAsText()
            Napier.e("$what 에러 - Status: $status, Body: $errorBody")
            throw Exception("$what failed: $status")
        }
        return this
    }

    /** `POST /auth/social/disconnect/{provider}` — 소셜 수단 해제. 409면 LastAuthMethodError. */
    suspend fun disconnectSocial(provider: AuthProvider): Result<HttpResponse> = runCatching {
        client.post("auth/social/disconnect/$provider") {
            contentType(ContentType.Application.Json)
            setBody(mapOf("provider" to provider))
        }.orThrowDisconnectFailure("disconnectSocial")
    }.onFailure { Napier.e("disconnectSocial 예외: ${it.message}", it) }
}
