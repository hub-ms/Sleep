package com.somniwave.app.data.remote.dto

import com.somniwave.app.data.remote.dto.response.WithdrawnAccountResponse
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WithdrawnAccountResponseTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `예전 서버의 restorable 키도 읽는다`() {
        val body = """{"message":"m","restorable":true,"restorableUntil":"2026-12-20T03:00:00"}"""
        val parsed = json.decodeFromString<WithdrawnAccountResponse>(body)
        assertTrue(parsed.isRestorable)
        assertEquals(null, parsed.status)
    }

    @Test
    fun `새 서버의 status 와 오프셋 시각을 읽는다`() {
        val body = """{"message":"m","isRestorable":false,"restorableUntil":"2026-12-15T10:00:00+09:00","status":"BLOCKED"}"""
        val parsed = json.decodeFromString<WithdrawnAccountResponse>(body)
        assertEquals("BLOCKED", parsed.status)
        assertEquals("2026-12-15T10:00:00+09:00", parsed.restorableUntil)
    }
}
