package com.soundsleeper.app.util.qa

import com.soundsleeper.app.util.FailureReason
import com.soundsleeper.app.util.classifyFailure
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.encodedPath
import kotlinx.coroutines.CancellationException
import kotlin.time.TimeSource

/**
 * 모든 API 호출의 결과를 SomniQA 로 남기는 Ktor 플러그인.
 * method·경로·HTTP 상태·소요 ms 만 기록하고, 헤더(Authorization, X-Social-Token)와 바디는 기록하지 않는다.
 *
 * 성공/실패 응답 → `HTTP`, 응답 자체를 못 받은 경우(타임아웃·오프라인) → `HTTP_FAIL`.
 * `area` 는 경로로 정한 기능 영역이라 `grep area=billing` 처럼 묶어 볼 수 있다.
 */
val QaHttpPlugin = createClientPlugin("QaHttp") {
    on(Send) { request ->
        if (!QaLog.isEnabled) return@on proceed(request)
        val method = request.method.value
        val path = request.url.encodedPath.ifEmpty { "/" }
        val started = TimeSource.Monotonic.markNow()
        try {
            val call = proceed(request)
            QaLog.log(
                QaEvent.HTTP,
                "method" to method,
                "path" to path,
                "status" to call.response.status.value,
                "ms" to started.elapsedNow().inWholeMilliseconds,
                "area" to qaHttpArea(path),
            )
            call
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            QaLog.log(
                QaEvent.HTTP_FAIL,
                "method" to method,
                "path" to path,
                "cause" to qaHttpCause(e),
                "error" to e::class.simpleName,
                "ms" to started.elapsedNow().inWholeMilliseconds,
                "area" to qaHttpArea(path),
            )
            throw e
        }
    }
}

/** 경로 → 기능 영역. 엑셀 실행방식의 [로그캣] 안내와 같은 이름을 쓴다. */
internal fun qaHttpArea(path: String): String {
    val p = path.trimStart('/')
    return when {
        p.startsWith("auth/refresh") -> "token_refresh"
        p.startsWith("auth/social") -> "login"
        p.startsWith("auth/logout") -> "logout"
        p.startsWith("auth/withdraw") -> "withdraw"
        p.startsWith("auth") || p.startsWith("user") -> "account"
        p.contains("billing") -> "billing"
        p.startsWith("sleep") -> "sleep_session"
        else -> p.substringBefore('/').ifEmpty { "root" }
    }
}

internal fun qaHttpCause(e: Throwable): String {
    val name = e::class.simpleName.orEmpty()
    return when {
        name.contains("Timeout", ignoreCase = true) -> "timeout"
        classifyFailure(e) == FailureReason.NETWORK -> "offline"
        else -> "other"
    }
}
