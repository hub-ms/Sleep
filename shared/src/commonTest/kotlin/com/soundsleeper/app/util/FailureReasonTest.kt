package com.soundsleeper.app.util

import com.soundsleeper.app.data.remote.api.ApiHttpException
import kotlin.test.Test
import kotlin.test.assertEquals

class FailureReasonTest {

    @Test
    fun `401 은 로그인 만료, 그 밖의 HTTP 실패는 서버 문제다`() {
        assertEquals(FailureReason.UNAUTHORIZED, classifyFailure(ApiHttpException(401, "")))
        assertEquals(FailureReason.SERVER, classifyFailure(ApiHttpException(500, "")))
        assertEquals(FailureReason.SERVER, classifyFailure(ApiHttpException(404, "")))
    }

    @Test
    fun `연결 실패는 네트워크 문제다`() {
        assertEquals(FailureReason.NETWORK, classifyFailure(kotlinx.io.IOException("timeout")))
    }

    @Test
    fun `기기 안의 작업에서 난 알 수 없는 예외는 기기 문제로 본다`() {
        assertEquals(FailureReason.LOCAL, classifyFailure(IllegalStateException("db"), isLocalOperation = true))
        assertEquals(FailureReason.UNKNOWN, classifyFailure(IllegalStateException("db")))
    }
}
