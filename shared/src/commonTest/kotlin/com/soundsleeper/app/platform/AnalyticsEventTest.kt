package com.soundsleeper.app.platform

import kotlin.test.Test
import kotlin.test.assertEquals

/** 이벤트 이름·파라미터는 Firebase 콘솔의 퍼널 정의와 이어지므로 바뀌면 안 된다. */
class AnalyticsEventTest {

    @Test
    fun `신규 가입은 sign_up, 기존 회원은 login 으로 남는다`() {
        assertEquals("sign_up", AnalyticsEvent.Login(method = "kakao", isNewUser = true).name)
        assertEquals("login", AnalyticsEvent.Login(method = "kakao", isNewUser = false).name)
        assertEquals(mapOf("method" to "kakao"), AnalyticsEvent.Login("kakao", true).params)
    }

    @Test
    fun `구독 시작 이벤트는 주기·체험·얼리버드 여부를 담는다`() {
        val event = AnalyticsEvent.SubscriptionStart(billingPeriod = "P1Y", hasTrial = true, earlyBird = true)

        assertEquals("subscription_start", event.name)
        assertEquals(
            mapOf("billing_period" to "P1Y", "has_trial" to "true", "early_bird" to "true"),
            event.params,
        )
    }
}
