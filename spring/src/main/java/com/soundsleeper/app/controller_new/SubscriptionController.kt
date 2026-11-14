package com.soundsleeper.app.controller_new

import com.soundsleeper.app.exception.BillingException
import com.soundsleeper.app.service_new.SubscriptionService
import com.soundsleeper.app.data.remote.dto.request.PurchaseVerifyRequest
import com.soundsleeper.app.data.remote.dto.request.RestorePurchasesRequest
import com.soundsleeper.app.data.remote.dto.response.SubscriptionResponse
import com.soundsleeper.app.dto_new.response.PricingTierResponse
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

@RestController
@RequestMapping("/api/billing")
class SubscriptionController(
    private val subscriptionService: SubscriptionService
) {
    private val log = LoggerFactory.getLogger(SubscriptionController::class.java)

    @PostMapping("/verify")
    fun verify(
        @AuthenticationPrincipal principal: User?,
        @RequestBody request: PurchaseVerifyRequest,
    ): ResponseEntity<SubscriptionResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        val response = subscriptionService.verifyAndGrant(principal.username.toLong(), request)
        return ResponseEntity.ok(response)
    }

    @PostMapping("/restore")
    fun restore(
        @AuthenticationPrincipal principal: User?,
        @RequestBody request: RestorePurchasesRequest,
    ): ResponseEntity<SubscriptionResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        val response = subscriptionService.restore(principal.username.toLong(), request)
        return ResponseEntity.ok(response)
    }

    @GetMapping("/status")
    fun status(
        @AuthenticationPrincipal principal: User?,
    ): ResponseEntity<SubscriptionResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        return ResponseEntity.ok(subscriptionService.currentStatus(principal.username.toLong()))
    }

    @GetMapping("/pricing-tier")
    fun pricingTier(
        @AuthenticationPrincipal principal: User?,
    ): ResponseEntity<PricingTierResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        return ResponseEntity.ok(subscriptionService.pricingTier(principal.username.toLong()))
    }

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
