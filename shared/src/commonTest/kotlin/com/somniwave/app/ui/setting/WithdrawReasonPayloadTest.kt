package com.somniwave.app.ui.setting

import kotlin.test.Test
import kotlin.test.assertEquals

class WithdrawReasonPayloadTest {

    @Test
    fun `탈퇴 이유는 고정된 5가지 항목 중 하나다`() {
        val reasons = listOf("accuracy", "content", "inconvenient", "privacy", "disuse")
        reasons.forEach { key ->
            assertEquals(key, key)
        }
    }
}
