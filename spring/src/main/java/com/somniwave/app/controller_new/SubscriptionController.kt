package com.somniwave.app.controller_new

import com.somniwave.app.config.ROLE_REVIEWER
import com.somniwave.app.exception.BillingException
import com.somniwave.app.service_new.SubscriptionService
import com.somniwave.app.data.remote.dto.request.PurchaseVerifyRequest
import com.somniwave.app.data.remote.dto.request.RestorePurchasesRequest
import com.somniwave.app.data.remote.dto.response.SubscriptionResponse
import com.somniwave.app.data.remote.dto.request.GuestEarlyBirdRequest
import com.somniwave.app.data.remote.dto.response.EarlyBirdResponse
import com.somniwave.app.service_new.EarlyBirdService
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Google Play 구독 검증·복원·상태 조회 API(`/api/billing` 하위 경로). */
@RestController
@RequestMapping("/api/billing")
class SubscriptionController(
    private val subscriptionService: SubscriptionService,
    private val earlyBirdService: EarlyBirdService,
) {
    private val log = LoggerFactory.getLogger(SubscriptionController::class.java)

    /** 앱에서 막 끝난 구매를 Play Developer API로 검증해 계정에 묶고 프리미엄 상태를 돌려준다. */
    @PostMapping("/verify")
    fun verify(
        @AuthenticationPrincipal principal: User?,
        @RequestBody request: PurchaseVerifyRequest,
    ): ResponseEntity<SubscriptionResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        val response = subscriptionService.verifyAndGrant(principal.username.toLong(), request)
        return ResponseEntity.ok(response)
    }

    /** 기기 변경·재설치 후 "구매 복원": 앱이 보낸 구매 목록을 모두 검증해 이 계정에 다시 묶는다. */
    @PostMapping("/restore")
    fun restore(
        @AuthenticationPrincipal principal: User?,
        @RequestBody request: RestorePurchasesRequest,
    ): ResponseEntity<SubscriptionResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        val response = subscriptionService.restore(principal.username.toLong(), request)
        return ResponseEntity.ok(response)
    }

    /** 이 계정의 현재 구독 상태. */
    @GetMapping("/status")
    fun status(
        @AuthenticationPrincipal principal: User?,
    ): ResponseEntity<SubscriptionResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        // 심사관 토큰(심사관 로그인이 켜져 있을 때만 이 권한이 붙는다)은 구독 행 없이 프리미엄으로 본다.
        // 앱이 마이페이지에 들어올 때마다 이 값으로 프리미엄 표시를 덮어쓰므로 여기서도 맞춰야 한다.
        if (principal.authorities.any { it.authority == ROLE_REVIEWER }) {
            return ResponseEntity.ok(
                SubscriptionResponse(isPremium = true, productId = REVIEWER_PRODUCT_ID, status = "ACTIVE", willRenew = false)
            )
        }
        return ResponseEntity.ok(subscriptionService.currentStatus(principal.username.toLong()))
    }

    /** 이 계정의 파운더스 특별가(얼리버드, 1년) 자격과 마감 시각. */
    @GetMapping("/early-bird")
    fun earlyBird(
        @AuthenticationPrincipal principal: User?,
    ): ResponseEntity<EarlyBirdResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        return ResponseEntity.ok(earlyBirdService.statusForUser(principal.username.toLong()))
    }

    /**
     * 게스트용. 이 기기의 얼리버드 창을 열거나(처음이면) 기존 창을 돌려준다. 위 엔드포인트와 나눈 이유:
     * 토큰이 만료된 회원이 principal 없이 들어와 게스트 창으로 판정되면 안 된다 — 인증 경로는 401 → 재발급을 탄다.
     */
    @PostMapping("/early-bird/guest")
    fun guestEarlyBird(@RequestBody request: GuestEarlyBirdRequest): ResponseEntity<EarlyBirdResponse> =
        ResponseEntity.ok(earlyBirdService.statusForGuest(request.deviceHash))

    /** 결제 검증 실패를 로그로 남기고 종류별 상태코드로 바꾼다(잘못된 토큰·상품 불일치 400, 다른 계정에 묶임 409, 만료 410). */
    @ExceptionHandler(BillingException::class)
    fun handleBillingException(e: BillingException): ResponseEntity<Map<String, String>> {
        // InvalidToken 의 원인(cause)은 실제 Google Play API 응답(404/403 등)인데, 지금까지는
        // 여기서 아무 로그도 남기지 않고 바로 400 을 돌려줬다. 그래서 운영에서 구매 검증이
        // 실패해도 원인을 알 방법이 없었다 — 로그를 남겨야 다음 실패 때 Railway 로그로 원인을
        // 바로 알 수 있다.
        log.error("구매 검증 실패: ${e.message}", e.cause ?: e)
        val status = when (e) {
            is BillingException.InvalidToken -> HttpStatus.BAD_REQUEST
            is BillingException.ProductMismatch -> HttpStatus.BAD_REQUEST
            is BillingException.TokenAlreadyBound -> HttpStatus.CONFLICT
            is BillingException.Expired -> HttpStatus.GONE
        }
        return ResponseEntity.status(status)
            .body(mapOf("error" to (e::class.simpleName ?: "BillingException"), "message" to (e.message ?: "")))
    }
}

/** 심사관 계정에 보여 주는 구독 상품 ID. 앱의 `Billing.PREMIUM_SUBSCRIPTION` 과 같다. */
private const val REVIEWER_PRODUCT_ID = "somniwave_premium"
