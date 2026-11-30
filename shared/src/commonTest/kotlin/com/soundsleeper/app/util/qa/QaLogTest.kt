package com.soundsleeper.app.util.qa

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QaLogTest {

    @AfterTest
    fun reset() {
        QaLog.sink = null
    }

    @Test
    fun noSinkMeansNoOutput() {
        QaLog.sink = null
        QaLog.log(QaEvent.APP_START, "a" to 1) // 예외 없이 아무 일도 없어야 한다
        assertFalse(QaLog.isEnabled)
    }

    @Test
    fun lineStartsWithEventNameAndScenarioIds() {
        val lines = mutableListOf<String>()
        QaLog.sink = { lines += it }
        QaLog.log(QaEvent.ALARM_CANCEL, "kind" to "wake_backup")
        assertEquals("ALARM_CANCEL [ALARM01-10] kind=wake_backup", lines.single())
    }

    @Test
    fun sensitiveKeysAreDropped() {
        val line = QaLog.format(
            QaEvent.LOGIN,
            "accessToken" to "abc", "refresh_token" to "def", "email" to "x",
            "Authorization" to "Bearer zzz", "authorizationCode" to "c", "provider" to "KAKAO",
        )
        assertFalse(line.contains("abc") || line.contains("def") || line.contains("zzz"), line)
        assertFalse(line.contains("accessToken") || line.contains("email="), line)
        assertTrue(line.endsWith("provider=KAKAO"), line)
    }

    @Test
    fun httpStatusKeysAreNotTreatedAsSensitive() {
        val line = QaLog.format(QaEvent.HTTP, "status" to 401, "statusCode" to 401, "errorCode" to "E1")
        assertTrue(line.contains("status=401") && line.contains("statusCode=401") && line.contains("errorCode=E1"), line)
    }

    @Test
    fun tokenAndEmailLookingValuesAreMasked() {
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NSJ9.abcdefghijk"
        val line = QaLog.format(
            QaEvent.HTTP_FAIL,
            "message" to "token=$jwt", "who" to "user@example.com", "hdr" to "Bearer abc.def.ghi",
        )
        assertFalse(line.contains("eyJ") || line.contains("@example.com") || line.contains("abc.def.ghi"), line)
        assertTrue(line.contains("***"), line)
    }

    @Test
    fun valuesWithSpacesAreQuotedAndNewlinesFlattened() {
        val line = QaLog.format(QaEvent.SCREEN, "name" to "a b\nc")
        assertTrue(line.endsWith("name=\"a b c\""), line)
    }

    @Test
    fun httpAreaAndCauseClassification() {
        assertEquals("token_refresh", qaHttpArea("/auth/refresh"))
        assertEquals("login", qaHttpArea("auth/social/KAKAO"))
        assertEquals("billing", qaHttpArea("api/billing/verify"))
        assertEquals("sleep_session", qaHttpArea("/sleep/session"))
        assertEquals("offline", qaHttpCause(kotlinx.io.IOException("x")))
        assertEquals("other", qaHttpCause(IllegalStateException("x")))
    }
}
