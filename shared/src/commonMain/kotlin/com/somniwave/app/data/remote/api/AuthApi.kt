package com.somniwave.app.data.remote.api

import com.somniwave.app.data.remote.dto.request.*
import com.somniwave.app.data.remote.dto.response.*
import com.somniwave.app.enum_.AuthProvider
import io.github.aakira.napier.Napier
import io.ktor.http.encodeURLParameter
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
    /** 신규 가입 때 얼리버드 창을 이 기기의 게스트 시작 시각에 맞추려고 보낸다. */
    private val deviceIdentity: com.somniwave.app.platform.DeviceIdentity? = null,
) {

    /**
     * @param restore 탈퇴 유예 기간이 남은 계정을 되살리며 로그인할지. 사용자가 복구에
     * 동의한 뒤에만 true 로 보낸다.
     */
    suspend fun socialLogin(
        provider: AuthProvider,
        accessToken: String,
        restore: Boolean = false,
        // 탈퇴 후 30일이 지난 계정(EXPIRED)을 지우고 새 계정으로 가입한다. 다른 구간이면 서버가 무시한다.
        startNew: Boolean = false,
    ): Result<AuthInfoResponse> = runCatching {
        Napier.i("API: socialLogin 시작 - provider=$provider")
        val response = client.post("auth/social/$provider") {
            contentType(ContentType.Application.Json)
            header("X-Social-Token", accessToken)
            deviceIdentity?.deviceHash()?.let { header("X-Device-Hash", it) }
            if (restore) parameter("restore", "true")
            if (startNew) parameter("startNew", "true")
        }
        if (response.status.value >= 400) {
            val errorBody = runCatching { response.bodyAsText() }.getOrDefault("")
            throwIfWithdrawn(response.status, errorBody)
            Napier.e("socialLogin API 에러 - Status: ${response.status}, Body: $errorBody")
            // 본문(서버 HTML·예외 문자열)은 로그에만 남기고 예외에는 상태코드만 싣는다 — 화면이 원인별 문구를 고른다.
            throw ApiHttpException(response.status.value, "Social login failed: ${response.status.value}")
        }
        response.body<AuthInfoResponse>().also { Napier.i("API: socialLogin 성공") }
    }.onFailure { Napier.e("API: socialLogin 예외 - ${it.message}", it) }

    /**
     * `POST /auth/reviewer` — 스토어 심사관 전용 로그인. 서버가 Firebase Authentication 으로 이메일·비밀번호를
     * 확인하고 읽기 전용 심사 토큰을 돌려준다. 404(꺼짐)·401(불일치)·429(시도 초과)는 [ApiHttpException].
     */
    suspend fun reviewerLogin(request: ReviewerLoginRequest): Result<AuthInfoResponse> = runCatching {
        val response = client.post("auth/reviewer") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (response.status.value >= 400) {
            Napier.e("reviewerLogin 에러 - Status: ${response.status}")
            throw ApiHttpException(response.status.value, "Reviewer login failed: ${response.status.value}")
        }
        response.body<AuthInfoResponse>()
    }.onFailure { Napier.e("API: reviewerLogin 예외 - ${it::class.simpleName}") }

    /** `POST /auth/connect/social` — 로그인한 계정에 소셜 수단을 연결한다. */
    suspend fun connectSocial(request: SocialConnectRequest): Result<Unit> = runCatching {
        val response = client.post("auth/connect/social") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (response.status.value >= 400) {
            val errorBody = runCatching { response.bodyAsText() }.getOrDefault("")
            throwIfWithdrawn(response.status, errorBody)
            Napier.e("connectSocial 에러 - Status: ${response.status}, Body: $errorBody")
            throw ApiHttpException(
                response.status.value,
                "Connect social failed: ${response.status.value}",
                code = reviewerReadOnlyCodeOrNull(response.status.value, errorBody),
            )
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
     * 서버는 탈퇴한 계정을 **410 Gone** 과 [WithdrawnAccountResponse] 본문으로만 알린다(AuthController).
     *
     * 🐛 예전에는 상태코드와 상관없이 본문에 "탈퇴"·"isRestorable" 같은 글자만 있어도 탈퇴 계정으로 보고,
     * 본문을 못 읽으면 `isRestorable = true` 로 떨어졌다. 그래서 재가입이 막힌(탈퇴 7일 이내) 계정에도
     * "복구할까요?"가 뜨고, 복구를 눌러도 서버가 다시 410 을 주니 같은 다이얼로그가 끝없이 반복됐다.
     * 이제 410 일 때만 해석하고, 본문을 못 읽으면 복구할 수 없는 쪽(안전한 쪽)으로 본다.
     */
    private fun throwIfWithdrawn(status: HttpStatusCode, errorBody: String) {
        if (status != HttpStatusCode.Gone) return
        val body = runCatching { lenientJson.decodeFromString<WithdrawnAccountResponse>(errorBody) }.getOrNull()
        throw WithdrawnAccountError(
            message = body?.message?.takeIf { it.isNotBlank() } ?: "탈퇴한 계정이에요.",
            isRestorable = body?.isRestorable ?: false,
            restorableUntil = body?.restorableUntil,
            status = body?.status,
            bodyParsed = body != null,
        )
    }

    /** 서버가 응답에 필드를 더해도 탈퇴 안내를 놓치지 않도록 모르는 키는 건너뛴다. */
    private val lenientJson = Json { ignoreUnknownKeys = true }

    /**
     * 클라이언트에 expectSuccess가 꺼져 있어 409도 예외 없이 돌아온다. 그대로 두면 호출부가
     * Result.success로 받아 해제되지 않은 provider를 UI에서 지워버리므로 여기서 상태를 해석한다.
     */
    private suspend fun HttpResponse.orThrowDisconnectFailure(what: String): HttpResponse {
        if (status == HttpStatusCode.Conflict) {
            throw LastAuthMethodError(bodyAsText().ifBlank { "마지막 로그인 수단은 해제할 수 없어요." })
        }
        if (!status.isSuccess()) {
            val errorBody = bodyAsText()
            Napier.e("$what 에러 - Status: $status, Body: $errorBody")
            throw ApiHttpException(status.value, "$what failed: $status", code = reviewerReadOnlyCodeOrNull(status.value, errorBody))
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
