package com.soundsleeper.app.ui.setting

import kotlin.test.Test
import kotlin.test.assertEquals

class WithdrawReasonPayloadTest {

    @Test
    fun `기타가 아니면 이유 key 그대로 보낸다`() {
        assertEquals("privacy", withdrawReasonPayload("privacy", otherText = "무시됨"))
    }

    @Test
    fun `기타 입력이 있으면 key 뒤에 붙이고 앞뒤 공백을 지운다`() {
        assertEquals("other: 알람이 너무 작아요", withdrawReasonPayload("other", "  알람이 너무 작아요 "))
    }

    @Test
    fun `기타 입력이 비어 있으면 key 만 보낸다`() {
        assertEquals("other", withdrawReasonPayload("other", "   "))
    }

    @Test
    fun `기타 입력은 최대 길이로 자른다`() {
        val payload = withdrawReasonPayload("other", "가".repeat(WITHDRAW_OTHER_TEXT_MAX + 50))
        assertEquals("other: " + "가".repeat(WITHDRAW_OTHER_TEXT_MAX), payload)
    }
}
