package com.soundsleeper.app.testing

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.soundsleeper.app.data.local.SleepDatabaseFactory
import com.soundsleeper.app.data.local.generated.SleepDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * JVM 단위 테스트용 인메모리 SQLite DB. 앱과 같은 어댑터([SleepDatabaseFactory])를 써서
 * DAO·Repository를 실제 쿼리로 검증한다. 테스트마다 새로 만들면 서로 격리된다.
 */
fun inMemoryDatabase(): SleepDatabase {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    SleepDatabase.Schema.create(driver)
    return SleepDatabaseFactory.create(driver)
}

/**
 * 요청을 기록하며 [handler]가 정한 응답을 돌려주는 가짜 HTTP 서버.
 * 앱과 같은 JSON 설정(ignoreUnknownKeys, isLenient)과 기준 주소를 쓴다.
 */
class FakeServer(
    private val handler: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { respondJson("{}") },
) {
    /** 지금까지 받은 요청(순서대로). */
    val requests = mutableListOf<HttpRequestData>()

    val client = HttpClient(MockEngine { request ->
        requests += request
        handler(request)
    }) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; isLenient = true })
        }
        defaultRequest { url("https://test.local/") }
    }
}

/** JSON 본문으로 응답한다. */
fun MockRequestHandleScope.respondJson(body: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
