package com.soundsleeper.app.data.remote.api

import com.soundsleeper.app.data.remote.dto.request.PurchaseVerifyRequest
import com.soundsleeper.app.data.remote.dto.request.RestorePurchasesRequest
import com.soundsleeper.app.data.remote.dto.response.PricingTierResponse
import com.soundsleeper.app.data.remote.dto.response.SubscriptionResponse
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

    /** 구가/신가 요금제 분기. */
    suspend fun getPricingTier(): Result<PricingTierResponse> = runCatching {
        val response = client.get("api/billing/pricing-tier")
        if (response.status.value >= 400) {
            throw Exception("Get pricing tier failed: ${response.status}")
        }
        response.body<PricingTierResponse>()
    }.onFailure { Napier.e("getPricingTier 예외: ${it.message}", it) }

    /** 로그인 전(게스트)용 요금제 분기: 지금 가입하면 어느 요금제 대상이 되는지. */
    suspend fun getPublicPricingTier(): Result<PricingTierResponse> = runCatching {
        val response = client.get("api/billing/pricing-tier/public")
        if (response.status.value >= 400) {
            throw Exception("Get public pricing tier failed: ${response.status}")
        }
        response.body<PricingTierResponse>()
    }.onFailure { Napier.e("getPublicPricingTier 예외: ${it.message}", it) }
}
