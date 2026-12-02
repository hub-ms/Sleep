package com.soundsleeper.app.dto_new.request

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

/** Pub/Sub 푸시 요청 본문의 바깥 봉투. 쓰지 않는 필드(subscription 등)는 무시한다. */
@JsonIgnoreProperties(ignoreUnknown = true)
data class PubSubPushEnvelope(
    val message: PubSubMessage,
)

/** Pub/Sub 메시지. [data]는 Base64로 인코딩된 DeveloperNotification JSON이다(messageId 등은 무시). */
@JsonIgnoreProperties(ignoreUnknown = true)
data class PubSubMessage(
    val data: String,
)

// Google Play가 보내는 실제 알림에는 여기서 다루지 않는 testNotification,
// oneTimeProductNotification 필드도 섞여 온다. ignoreUnknown 없이는 그런 알림마다
// 역직렬화가 통째로 실패해 subscriptionNotification이 와도 처리를 못 하는 게 아니라,
// 애초에 파싱 단계에서 막혀 RtdnWebhookController가 "파싱 불가 페이로드"로 오인하고
// 조용히 무시해버린다.
//
// voidedPurchaseNotification(환불/강제취소)은 자동 권한 해제 없이 로그만 남긴다 —
// RtdnWebhookController 참고.
@JsonIgnoreProperties(ignoreUnknown = true)
data class DeveloperNotification(
    val subscriptionNotification: SubscriptionNotification? = null,
    val voidedPurchaseNotification: VoidedPurchaseNotification? = null,
)

/**
 * 구독 상태 변경 알림(갱신·취소·만료 등). [notificationType]은 Play 문서의 정수 코드다.
 * version·subscriptionId 같은 나머지 필드는 읽지 않는다. 컨트롤러가 기본 설정 jacksonObjectMapper
 * (모르는 필드면 실패)로 파싱하므로, ignoreUnknown 이 빠지면 실제 알림 전체가 파싱 실패로 버려진다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class SubscriptionNotification(
    val notificationType: Int,
    val purchaseToken: String,
)

// productType: 1 = 구독, 2 = 일회성 상품. refundType: 1 = 전체 환불, 2 = 부분 환불.
@JsonIgnoreProperties(ignoreUnknown = true)
data class VoidedPurchaseNotification(
    val purchaseToken: String,
    val orderId: String? = null,
    val productType: Int? = null,
    val refundType: Int? = null,
)
