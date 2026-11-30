package com.soundsleeper.app.data.remote.dto.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 구매 검증 요청(상품 ID, 구매 토큰, 주문 번호). */
@Serializable
data class PurchaseVerifyRequest(
    @SerialName("productId") val productId: String,
    @SerialName("purchaseToken") val purchaseToken: String,
    @SerialName("orderId") val orderId: String? = null,
)

/** 구매 복원 요청(검증할 구매 목록). */
@Serializable
data class RestorePurchasesRequest(
    @SerialName("purchases") val purchases: List<PurchaseVerifyRequest>,
)
