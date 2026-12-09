package com.somniwave.app.controller_new

import com.somniwave.app.dto_new.response.WithdrawnAccountResponse
import com.somniwave.app.exception.LastAuthMethodException
import com.somniwave.app.exception.WithdrawnAccountException
import com.somniwave.app.exception.ReviewerLoginException
import com.somniwave.app.service_new.AuthService
import com.somniwave.app.service_new.ReviewerAuthService
import com.somniwave.app.data.remote.dto.request.ReviewerLoginRequest
import jakarta.servlet.http.HttpServletRequest
import com.somniwave.app.data.remote.dto.request.SocialConnectRequest
import com.somniwave.app.data.remote.dto.response.AuthInfoResponse
import com.somniwave.app.enum_.AuthProvider
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User
import org.springframework.web.bind.annotation.*
import org.springframework.web.client.RestClientException

/** 소셜 로그인, 토큰 재발급, 로그인 수단 연결·해제, 로그아웃, 탈퇴 API(`/auth` 하위 경로). */
@RestController
@RequestMapping("/auth")
class AuthController(
    private val authService: AuthService,
    private val reviewerAuthService: ReviewerAuthService,
) {
    private val log = LoggerFactory.getLogger(AuthController::class.java)

    /**
     * @param restore 탈퇴 유예 기간이 남은 계정을 되살리며 로그인할지. 앱이 사용자에게
     * 복구 여부를 물어 동의를 받은 뒤에만 true 로 보낸다.
     */
    @PostMapping("/social/{provider}")
    fun socialLogin(
        @PathVariable provider: AuthProvider,
        @RequestHeader("X-Social-Token") socialToken: String,
        @RequestParam(value = "restore", required = false, defaultValue = "false") restore: Boolean,
        // 탈퇴 후 30일이 지난 계정(EXPIRED)을 지우고 새 계정으로 가입할지. 다른 구간에서는 무시된다.
        @RequestParam(value = "startNew", required = false, defaultValue = "false") startNew: Boolean,
        // 기기 ID 의 SHA-256. 신규 가입 때 얼리버드 창을 이 기기의 게스트 시작 시각에 맞춘다(EarlyBirdService).
        @RequestHeader("X-Device-Hash", required = false) deviceHash: String?,
    ): ResponseEntity<AuthInfoResponse> {
        log.info("[AUTH02-01] Social login requested: provider={}, restore={}, startNew={}", provider, restore, startNew)
        return ResponseEntity.ok(
            authService.socialLogin(provider, socialToken.removePrefix("Bearer "), restore, startNew, deviceHash)
        )
    }

    /**
     * 스토어 심사관 전용 로그인. 플래그가 꺼져 있으면 404, 이메일·비밀번호가 틀리거나 Firebase 계정이
     * 사용 중지됐으면 401, 실패가 너무 많으면 429. 성공하면 읽기 전용 심사 토큰을 돌려준다.
     */
    @PostMapping("/reviewer")
    fun reviewerLogin(
        @RequestBody request: ReviewerLoginRequest,
        httpRequest: HttpServletRequest,
    ): ResponseEntity<AuthInfoResponse> =
        ResponseEntity.ok(reviewerAuthService.login(request.email, request.password, httpRequest.remoteAddr ?: "unknown"))

    /** AuthApi.refreshToken — Authorization: Bearer {refreshToken} */
    @PostMapping("/refresh")
    fun refreshToken(
        @RequestHeader(HttpHeaders.AUTHORIZATION) authorization: String
    ): ResponseEntity<AuthInfoResponse> {
        log.info("[AUTH05-03] Token refresh requested via refresh token")
        return ResponseEntity.ok(authService.refreshToken(authorization.removePrefix("Bearer ")))
    }

    /** AuthApi.logout */
    @PostMapping("/logout")
    fun logout(
        @AuthenticationPrincipal principal: User?,
        @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) authHeader: String?
    ): ResponseEntity<Unit> {
        log.info("AUTH-04-02: Logout requested for user={}, tokenPresent={}", principal?.username, authHeader != null)
        // 이미 인증이 풀린 상태여도 앱의 로컬 정리는 진행되어야 하므로 200으로 응답
        principal?.let {
            authService.logout(it.username.toLong(), authHeader?.removePrefix("Bearer "))
        }
        return ResponseEntity.ok().build()
    }

    // ===== 계정 연결 / 해제 =====

    /** AuthApi.connectSocial */
    @PostMapping("/connect/social")
    fun connectSocial(
        @AuthenticationPrincipal principal: User?,
        @RequestBody request: SocialConnectRequest
    ): ResponseEntity<Void> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        authService.connectSocial(principal.username.toLong(), request.provider, request.accessToken)
        return ResponseEntity.ok().build()
    }

    /** AuthApi.disconnectSocial — 바디는 무시하고 경로 변수만 사용 */
    @PostMapping("/social/disconnect/{provider}")
    fun disconnectSocial(
        @AuthenticationPrincipal principal: User?,
        @PathVariable provider: AuthProvider
    ): ResponseEntity<Void> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        authService.disconnectSocial(principal.username.toLong(), provider)
        return ResponseEntity.ok().build()
    }

    // ===== 탈퇴 =====

    /** AuthApi.withdraw */
    @DeleteMapping("/withdraw")
    fun withdraw(
        @AuthenticationPrincipal principal: User?,
        @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) authHeader: String?,
        @RequestParam(value = "reason", required = false) reason: String?
    ): ResponseEntity<Unit> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        log.info(
            "[AUTH11-04] 회원탈퇴 요청: userId={} reason={}",
            principal.username,
            sanitizeWithdrawReason(reason),
        )
        authService.withdraw(principal.username.toLong(), authHeader?.removePrefix("Bearer "))
        return ResponseEntity.ok().build()
    }

    // ===== 예외 → 상태코드 =====

    /** 심사관 로그인 실패 → 404(꺼짐) / 401(자격 불일치) / 429(시도 초과). 본문에 원인을 자세히 쓰지 않는다. */
    @ExceptionHandler(ReviewerLoginException::class)
    fun handleReviewerLogin(e: ReviewerLoginException): ResponseEntity<Unit> =
        ResponseEntity.status(
            when (e) {
                is ReviewerLoginException.Disabled -> HttpStatus.NOT_FOUND
                is ReviewerLoginException.Failed -> HttpStatus.UNAUTHORIZED
                is ReviewerLoginException.RateLimited -> HttpStatus.TOO_MANY_REQUESTS
            }
        ).build()

    /** 마지막 로그인 수단 해제 시도 → 409 (앱은 이 코드로 차단 모달을 띄움) */
    @ExceptionHandler(LastAuthMethodException::class)
    fun handleLastAuthMethod(e: LastAuthMethodException): ResponseEntity<String> =
        ResponseEntity.status(HttpStatus.CONFLICT).body(e.message)

    /**
     * 탈퇴한 계정으로 로그인 시도 → 410 Gone.
     *
     * 409 는 이미 '마지막 로그인 수단 해제'가 쓰고 있어 앱이 두 경우를 구분할 수 없다.
     * 복구 가능 여부는 [WithdrawnAccountResponse.isRestorable]로 구조화해서 전달한다 —
     * 앱이 이 값으로 "복구하시겠어요?"와 "새로 가입해 주세요" 화면을 구분한다.
     */
    @ExceptionHandler(WithdrawnAccountException::class)
    fun handleWithdrawnAccount(e: WithdrawnAccountException): ResponseEntity<WithdrawnAccountResponse> =
        ResponseEntity.status(HttpStatus.GONE).body(
            WithdrawnAccountResponse(
                message = e.message ?: "",
                isRestorable = e.isRestorable,
                restorableUntil = e.restorableUntil?.atZone(java.time.ZoneId.systemDefault())?.toOffsetDateTime(),
                status = e.status,
            )
        )

    /** 잘못된 요청 값(존재하지 않는 사용자, 잘못된 토큰 등)은 400과 사유로 돌려준다. */
    @ExceptionHandler(IllegalArgumentException::class)
    fun handleBadRequest(e: IllegalArgumentException): ResponseEntity<String> =
        ResponseEntity.badRequest().body(e.message)

    /** 카카오·구글 토큰 검증 호출이 실패하면 400으로 돌려준다(앱이 다시 로그인하도록). */
    @Suppress("unused")
    @ExceptionHandler(RestClientException::class)
    fun handleRestClient(e: RestClientException): ResponseEntity<String> =
        ResponseEntity.badRequest().body("소셜 로그인 외부 인증 실패: ${e.message}")

    /** 이미 다른 계정에 묶인 소셜 계정을 연결하려 할 때 등 유니크 제약 위반은 409로 돌려준다. */
    @Suppress("unused")
    @ExceptionHandler(DataIntegrityViolationException::class)
    fun handleDataIntegrity(e: DataIntegrityViolationException): ResponseEntity<String> =
        ResponseEntity.status(HttpStatus.CONFLICT).body("이미 가입되거나 연결된 계정입니다: ${e.message}")

    /** 서비스가 check/require 로 막은 상태 오류 → 409 (본문에 사유) */
    @ExceptionHandler(IllegalStateException::class)
    fun handleConflict(e: IllegalStateException): ResponseEntity<String> =
        ResponseEntity.status(HttpStatus.CONFLICT).body(e.message)
}

/** 탈퇴 이유 로그용 정리: 제어문자(줄바꿈 등) 제거, 최대 [MAX_WITHDRAW_REASON_LOG]자. 없으면 "-". */
internal fun sanitizeWithdrawReason(reason: String?): String =
    reason?.replace(Regex("\\p{Cntrl}"), " ")?.trim()?.take(MAX_WITHDRAW_REASON_LOG)
        ?.takeIf { it.isNotEmpty() } ?: "-"

private const val MAX_WITHDRAW_REASON_LOG = 250
