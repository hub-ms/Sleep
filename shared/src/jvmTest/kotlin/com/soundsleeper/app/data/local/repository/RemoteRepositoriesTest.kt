package com.soundsleeper.app.data.local.repository

import com.russhwolf.settings.MapSettings
import com.soundsleeper.app.data.remote.api.SleepAdviceApi
import com.soundsleeper.app.data.remote.api.VersionApi
import com.soundsleeper.app.testing.FakeServer
import com.soundsleeper.app.testing.respondJson
import com.soundsleeper.app.util.SleepAdviceAnalyzer
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 서버 호출만 하는 저장소들(버전, 수면 조언·브리핑)의 성공/실패/캐시 동작. */
class RemoteRepositoriesTest {

    @Test
    fun `최신 버전은 상대 경로로 요청한다(이중 슬래시가 생기지 않는다)`() = runTest {
        val server = FakeServer { respondJson("""{"version":"1.2.0"}""") }

        val latest = VersionRepositoryImpl(VersionApi(server.client)).getLatestVersion()

        assertEquals("1.2.0", latest)
        assertEquals("/api/v1/version/latest", server.requests.single().url.encodedPath)
    }

    @Test
    fun `버전 조회가 실패하면 null(최신으로 간주)`() = runTest {
        val server = FakeServer { respondError(HttpStatusCode.InternalServerError) }

        assertNull(VersionRepositoryImpl(VersionApi(server.client)).getLatestVersion())
    }

    @Test
    fun `브리핑을 받으면 캐시하고, 이후 실패하면 마지막 브리핑을 돌려준다`() = runTest {
        var fail = false
        val server = FakeServer {
            if (fail) respondError(HttpStatusCode.Forbidden)
            else respondJson("""{"briefingText":"깊고 안정적인 밤이었어요."}""")
        }
        val repo = SleepAdviceRepositoryImpl(SleepAdviceApi(server.client), MapSettings())

        assertEquals("깊고 안정적인 밤이었어요.", repo.getBriefing())
        fail = true
        assertEquals("깊고 안정적인 밤이었어요.", repo.getBriefing())
        assertEquals("/api/sleep-advice/briefing", server.requests.first().url.encodedPath)
    }

    @Test
    fun `받은 적 없는 브리핑이 실패하면 null`() = runTest {
        val server = FakeServer { respondError(HttpStatusCode.Forbidden) }

        assertNull(SleepAdviceRepositoryImpl(SleepAdviceApi(server.client), MapSettings()).getBriefing())
    }

    @Test
    fun `판정할 수 없는 세션은 서버를 부르지 않고 규칙 문구를 쓴다`() = runTest {
        val server = FakeServer()
        val repo = SleepAdviceRepositoryImpl(SleepAdviceApi(server.client), MapSettings())

        val advice = repo.getAdvice(sessionId = "", findings = emptyList())

        assertFalse(advice.isFromServer)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun `서버 조언은 세션별로 캐시해 두 번째에는 요청하지 않는다`() = runTest {
        val server = FakeServer { respondJson("""{"sessionId":"s1","adviceText":"오늘은 조금 일찍 누워 보세요.","source":"LLM"}""") }
        val repo = SleepAdviceRepositoryImpl(SleepAdviceApi(server.client), MapSettings())
        val finding = SleepAdviceAnalyzer.Finding(
            code = SleepAdviceAnalyzer.FindingCode.LOW_SLEEP_EFFICIENCY,
            severity = SleepAdviceAnalyzer.Severity.WARNING,
            measured = 70.0,
            threshold = 85.0,
            fallbackText = "수면 효율이 낮아요.",
        )

        val first = repo.getAdvice("s1", listOf(finding))
        val second = repo.getAdvice("s1", listOf(finding))

        assertTrue(first.isFromServer && second.isFromServer)
        assertEquals("오늘은 조금 일찍 누워 보세요.", second.text)
        assertEquals(1, server.requests.size)
    }
}
