package com.soundsleeper.app.ui.navigation

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuickStartRequestTest {

    @AfterTest
    fun reset() {
        QuickStartRequest.consume()
    }

    @Test
    fun `요청이 없으면 consume은 false다`() {
        QuickStartRequest.consume()

        assertFalse(QuickStartRequest.consume())
        assertFalse(QuickStartRequest.pending.value)
    }

    @Test
    fun `요청은 한 번만 꺼낼 수 있다`() {
        QuickStartRequest.request()
        assertTrue(QuickStartRequest.pending.value)

        assertTrue(QuickStartRequest.consume())
        assertFalse(QuickStartRequest.consume(), "같은 요청으로 측정이 두 번 시작되면 안 된다")
        assertFalse(QuickStartRequest.pending.value)
    }

    @Test
    fun `소비 전에 여러 번 요청해도 하나로 합쳐진다`() {
        QuickStartRequest.request()
        QuickStartRequest.request()

        assertTrue(QuickStartRequest.consume())
        assertFalse(QuickStartRequest.consume())
    }
}
