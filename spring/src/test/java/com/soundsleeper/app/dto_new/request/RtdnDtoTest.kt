package com.soundsleeper.app.dto_new.request

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * 실제 Play RTDN 모양의 JSON 이, 읽지 않는 필드(version·packageName·eventTimeMillis·subscriptionId 등)를
 * 담고 있어도 파싱되는지. RtdnWebhookController 는 기본 설정 jacksonObjectMapper(모르는 필드면 실패)를
 * 쓰므로, DTO 에 ignoreUnknown 이 빠지면 알림이 통째로 버려진다.
 */
class RtdnDtoTest {
    private val objectMapper = jacksonObjectMapper()

    @Test
    fun `구독 알림은 읽지 않는 필드가 있어도 토큰과 타입을 읽는다`() {
        val json = """
            {
              "version": "1.0",
              "packageName": "com.soundsleeper.app",
              "eventTimeMillis": "1764633600000",
              "subscriptionNotification": {
                "version": "1.0",
                "notificationType": 4,
                "purchaseToken": "tok-1",
                "subscriptionId": "somniwave_premium"
              }
            }
        """.trimIndent()

        val notification = objectMapper.readValue<DeveloperNotification>(json)

        assertEquals("tok-1", notification.subscriptionNotification?.purchaseToken)
        assertEquals(4, notification.subscriptionNotification?.notificationType)
        assertNull(notification.voidedPurchaseNotification)
    }

    @Test
    fun `테스트 알림과 환불 알림의 추가 필드도 무시한다`() {
        val test = objectMapper.readValue<DeveloperNotification>(
            """{"version":"1.0","packageName":"p","eventTimeMillis":"1","testNotification":{"version":"1.0"}}"""
        )
        assertNull(test.subscriptionNotification)

        val voided = objectMapper.readValue<DeveloperNotification>(
            """{"voidedPurchaseNotification":{"purchaseToken":"tok-2","orderId":"GPA.1","productType":1,"refundType":1,"extra":true}}"""
        )
        assertEquals("tok-2", voided.voidedPurchaseNotification?.purchaseToken)
        assertEquals("GPA.1", voided.voidedPurchaseNotification?.orderId)
    }

    @Test
    fun `Pub-Sub 봉투의 messageId·publishTime·subscription 은 무시한다`() {
        val envelope = objectMapper.readValue<PubSubPushEnvelope>(
            """{"message":{"data":"e30=","messageId":"1","publishTime":"2026-12-02T00:00:00Z","attributes":{}},"subscription":"projects/x/subscriptions/y"}"""
        )
        assertEquals("e30=", envelope.message.data)
    }
}
