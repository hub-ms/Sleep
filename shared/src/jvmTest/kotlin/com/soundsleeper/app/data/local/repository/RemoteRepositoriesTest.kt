package com.soundsleeper.app.data.local.repository

import com.soundsleeper.app.data.remote.api.VersionApi
import com.soundsleeper.app.testing.FakeServer
import com.soundsleeper.app.testing.respondJson
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 서버 호출만 하는 저장소들(버전)의 성공/실패/캐시 동작. */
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
}
