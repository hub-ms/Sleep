package com.soundsleeper.app.ui.paywall

import kotlin.test.Test
import kotlin.test.assertEquals

class PriceFormatTest {

    @Test
    fun `원화는 통화 기호를 떼고 원을 붙인다`() {
        assertEquals("39,000원", formatPriceAsWonText("₩39,000", "KRW"))
    }

    @Test
    fun `원화가 아니면 Play 가 준 문자열을 그대로 쓴다`() {
        assertEquals("$9.99", formatPriceAsWonText("$9.99", "USD"))
        assertEquals("¥1,200", formatPriceAsWonText("¥1,200", "JPY"))
    }
}
