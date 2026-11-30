package com.soundsleeper.app.util

import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock

class JwtLocalParserTest {

    private val parser = JwtLocalParser()

    /** 서명은 검사하지 않으므로 헤더·서명 자리는 아무 값이어도 된다. payload만 base64url(패딩 없음)로 만든다. */
    private fun token(payloadJson: String): String {
        val payload = Base64.UrlSafe.encode(payloadJson.encodeToByteArray()).trimEnd('=')
        return "header.$payload.signature"
    }

    @Test
    fun `base64url payload를 패딩 없이도 원래 JSON으로 되돌린다`() {
        val json = """{"sub":"12","name":"잠?>"}""" // '?>' 는 base64url 에서 '-' '_' 가 나오게 한다
        assertEquals(json, parser.decodePayload(token(json)))
    }

    @Test
    fun `점으로 나뉜 세 부분이 아니면 거부한다`() {
        assertFailsWith<IllegalArgumentException> { parser.decodePayload("only.two") }
    }

    @Test
    fun `만료 시각이 충분히 남았으면 만료가 아니다`() {
        val exp = Clock.System.now().epochSeconds + 3_600
        assertFalse(parser.isExpired(token("""{"exp":$exp}""")))
    }

    @Test
    fun `만료 시각이 허용 오차 안으로 들어오면 만료로 본다`() {
        val exp = Clock.System.now().epochSeconds + 10
        assertTrue(parser.isExpired(token("""{"exp":$exp}"""), skewSeconds = 30))
    }

    @Test
    fun `exp가 없거나 형식이 깨진 토큰은 만료로 본다`() {
        assertTrue(parser.isExpired(token("""{"sub":"1"}""")))
        assertTrue(parser.isExpired("not-a-jwt"))
    }
}
