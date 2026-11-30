package com.soundsleeper.app.data.local.repository

import com.russhwolf.settings.MapSettings
import com.soundsleeper.app.data.local.PendingSessionSyncStore
import com.soundsleeper.app.data.local.dao.SleepSessionDao
import com.soundsleeper.app.data.remote.api.SleepSessionApi
import com.soundsleeper.app.data.sleep.PredictionHistoryManager
import com.soundsleeper.app.data.sleep.SleepSessionFactory
import com.soundsleeper.app.data.sleep.SleepStageTimelineGenerator
import com.soundsleeper.app.data.sleep.SleepStatisticsCalculator
import com.soundsleeper.app.platform.SleepStageClassifier
import com.soundsleeper.app.testing.FakeServer
import com.soundsleeper.app.testing.TestModels
import com.soundsleeper.app.testing.inMemoryDatabase
import com.soundsleeper.app.testing.respondJson
import com.soundsleeper.app.util.SleepAnalyzer
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 실제 DAO(인메모리 SQLite)와 실제 API 클래스(MockEngine)로 수면 기록 저장소를 검증한다. */
class SleepSessionRepositoryImplTest {

    private fun repository(
        server: FakeServer,
        pendingSync: PendingSessionSyncStore? = null,
    ): Pair<SleepSessionRepositoryImpl, SleepSessionDao> {
        val dao = SleepSessionDao(inMemoryDatabase())
        val repo = SleepSessionRepositoryImpl(
            sleepSessionDao = dao,
            sleepSessionApi = SleepSessionApi(server.client),
            predictionHistoryManager = PredictionHistoryManager(),
            sleepStatisticsCalculator = SleepStatisticsCalculator(),
            sleepStageTimelineGenerator = SleepStageTimelineGenerator(),
            sleepSessionFactory = SleepSessionFactory(),
            sleepAnalyzer = SleepAnalyzer(SleepStageClassifier()),
            pendingSync = pendingSync,
        )
        return repo to dao
    }

    @Test
    fun `업로드에 실패했던 세션은 다시 올리고 성공하면 대기 목록에서 뺀다`() = runTest {
        val server = FakeServer { respondJson("{}") }
        val store = PendingSessionSyncStore(MapSettings())
        val (repo, dao) = repository(server, store)
        dao.insertSession(TestModels.session(sessionId = "night-1"))
        store.add("night-1")

        val synced = repo.syncPendingSessions()

        assertEquals(1, synced)
        assertTrue(store.pendingIds().isEmpty())
        assertEquals("/sleep/session", server.requests.single().url.encodedPath)
    }

    @Test
    fun `다시 올리기도 실패하면 대기 목록에 남는다`() = runTest {
        val server = FakeServer { respondError(HttpStatusCode.ServiceUnavailable) }
        val store = PendingSessionSyncStore(MapSettings())
        val (repo, dao) = repository(server, store)
        dao.insertSession(TestModels.session(sessionId = "night-1"))
        store.add("night-1")

        assertEquals(0, repo.syncPendingSessions())
        assertEquals(setOf("night-1"), store.pendingIds())
    }

    @Test
    fun `그사이 지워진 세션은 올리지 않고 대기 목록에서만 뺀다`() = runTest {
        val server = FakeServer { respondJson("{}") }
        val store = PendingSessionSyncStore(MapSettings())
        val (repo, _) = repository(server, store)
        store.add("gone")

        assertEquals(0, repo.syncPendingSessions())
        assertTrue(store.pendingIds().isEmpty())
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun `리포트를 지우면 로컬에서 지우고 서버에도 같은 세션 삭제를 요청한다`() = runTest {
        val server = FakeServer { respondJson("", HttpStatusCode.NoContent) }
        val (repo, dao) = repository(server)
        dao.insertSession(TestModels.session(sessionId = "night-1"))

        repo.deleteSession("night-1")

        assertNull(dao.getSessionById("night-1"))
        val request = server.requests.single()
        assertEquals(HttpMethod.Delete, request.method)
        assertEquals("/api/sleep-session/night-1", request.url.encodedPath)
    }

    @Test
    fun `서버 삭제가 실패해도 로컬 삭제는 유지된다`() = runTest {
        val server = FakeServer { respondError(HttpStatusCode.ServiceUnavailable) }
        val (repo, dao) = repository(server)
        dao.insertSession(TestModels.session(sessionId = "night-2"))

        repo.deleteSession("night-2")

        assertNull(dao.getSessionById("night-2"))
    }

    @Test
    fun `데이터 초기화는 서버가 성공했을 때만 로컬을 비운다`() = runTest {
        val failing = FakeServer { respondError(HttpStatusCode.InternalServerError) }
        val (failRepo, failDao) = repository(failing)
        failDao.insertSession(TestModels.session(sessionId = "keep"))

        assertTrue(failRepo.deleteAllSessions().isFailure)
        assertNotNull(failDao.getSessionById("keep"), "서버 삭제 실패 시 로컬만 비우면 다음 동기화로 되살아난다")

        val ok = FakeServer { respondJson("", HttpStatusCode.NoContent) }
        val (okRepo, okDao) = repository(ok)
        okDao.insertSession(TestModels.session(sessionId = "gone"))

        assertTrue(okRepo.deleteAllSessions().isSuccess)
        assertNull(okDao.getSessionById("gone"))
        assertEquals("/api/sleep-session/reset", ok.requests.single().url.encodedPath)
    }

    @Test
    fun `날짜·범위·최신 조회가 저장된 세션을 돌려준다`() = runTest {
        val (repo, dao) = repository(FakeServer())
        dao.insertSession(TestModels.session(sessionId = "a", date = LocalDate(2026, 11, 19), createdAt = 1L))
        dao.insertSession(TestModels.session(sessionId = "b", date = LocalDate(2026, 11, 21), createdAt = 2L))

        assertEquals("b", repo.getSessionByDate(LocalDate(2026, 11, 21))?.sessionId)
        assertEquals(
            setOf("a", "b"),
            repo.getSessionByDateRange(LocalDate(2026, 11, 18), LocalDate(2026, 11, 22)).map { it.sessionId }.toSet(),
        )
        assertEquals("b", repo.getLatestSession()?.sessionId)
        assertEquals("a", repo.getSessionById("a")?.sessionId)
    }

    @Test
    fun `모델이 없는 플랫폼에서는 측정 전 모델 초기화가 실패로 돌아온다`() = runTest {
        val (repo, _) = repository(FakeServer())

        assertTrue(repo.initializeModel().isFailure)
    }
}
