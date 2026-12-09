package com.somniwave.app.data.remote.api

import com.somniwave.app.data.remote.dto.request.PurchaseVerifyRequest
import com.somniwave.app.data.remote.dto.request.RestorePurchasesRequest
import com.somniwave.app.data.remote.dto.request.GuestEarlyBirdRequest
import com.somniwave.app.data.remote.dto.response.EarlyBirdResponse
import com.somniwave.app.data.remote.dto.response.SubscriptionResponse
import io.github.aakira.napier.Napier
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*

/** 구독 결제 API 클라이언트(`/api/billing`). */
class BillingApi(
    private val client: HttpClient
) {
    /** 구매 하나를 서버에서 검증한다. */
    suspend fun verifyPurchase(request: PurchaseVerifyRequest): Result<SubscriptionResponse> = runCatching {
        val response = client.post("api/billing/verify") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (response.status.value >= 400) {
            val errorBody = response.bodyAsText()
            Napier.e("verifyPurchase API 에러 - Status: ${response.status}, Body: $errorBody")
            throw Exception("Verify purchase failed: ${response.status} - $errorBody")
        }
        response.body<SubscriptionResponse>()
    }.onFailure { Napier.e("verifyPurchase 예외: ${it.message}", it) }

    /** 여러 구매를 서버에서 다시 검증해 이 계정에 묶는다. */
    suspend fun restorePurchases(request: RestorePurchasesRequest): Result<SubscriptionResponse> = runCatching {
        val response = client.post("api/billing/restore") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (response.status.value >= 400) {
            val errorBody = response.bodyAsText()
            Napier.e("restorePurchases API 에러 - Status: ${response.status}, Body: $errorBody")
            throw Exception("Restore purchases failed: ${response.status} - $errorBody")
        }
        response.body<SubscriptionResponse>()
    }.onFailure { Napier.e("restorePurchases 예외: ${it.message}", it) }

    /** 현재 구독 상태. */
    suspend fun getStatus(): Result<SubscriptionResponse> = runCatching {
        val response = client.get("api/billing/status")
        if (response.status.value >= 400) {
            throw Exception("Get subscription status failed: ${response.status}")
        }
        response.body<SubscriptionResponse>()
    }.onFailure { Napier.e("getStatus 예외: ${it.message}", it) }

    /** 이 계정의 24시간 얼리버드 자격. */
    suspend fun getEarlyBird(): Result<EarlyBirdResponse> = runCatching {
        val response = client.get("api/billing/early-bird")
        if (response.status.value >= 400) {
            throw Exception("Get early bird failed: ${response.status}")
        }
        response.body<EarlyBirdResponse>()
    }.onFailure { Napier.e("getEarlyBird 예외: ${it.message}", it) }

    /** 게스트: 이 기기의 얼리버드 창을 열거나(처음이면) 기존 창을 받는다. */
    suspend fun startGuestEarlyBird(deviceHash: String): Result<EarlyBirdResponse> = runCatching {
        val response = client.post("api/billing/early-bird/guest") {
            contentType(ContentType.Application.Json)
            setBody(GuestEarlyBirdRequest(deviceHash))
        }
        if (response.status.value >= 400) {
            throw Exception("Start guest early bird failed: ${response.status}")
        }
        response.body<EarlyBirdResponse>()
    }.onFailure { Napier.e("startGuestEarlyBird 예외: ${it.message}", it) }
}
