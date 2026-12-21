package com.somniwave.app.util

import com.somniwave.app.data.remote.api.ApiHttpException
import com.somniwave.app.data.remote.api.REVIEWER_READ_ONLY_CODE

/**
 * 실패를 사용자에게 설명할 수 있는 원인으로 나눈다. 화면은 이 값으로 "왜 실패했는지" 문구를 고른다.
 *
 * 예전에는 원인과 상관없이 "실패했어요. 잠시 후 다시 시도해 주세요." 한 문장만 보여줘서,
 * 와이파이가 끊긴 사용자와 서버 장애를 만난 사용자가 같은 안내를 받았다.
 */
enum class FailureReason {
    /** 인터넷 연결 문제(연결 실패, 타임아웃, DNS 실패 등). */
    NETWORK,

    /** 로그인이 만료됐다(401). */
    UNAUTHORIZED,

    /** 서버가 요청을 처리하지 못했다(5xx 또는 예상하지 못한 4xx). */
    SERVER,

    /** 기기 안(로컬 DB 등)에서 실패했다. */
    LOCAL,

    /** 스토어 심사관 계정이라 막힌 기능이다(서버가 403 REVIEWER_READ_ONLY). */
    READ_ONLY,

    /** 분류된 원인이 없는 예기치 못한 실패다. */
    UNKNOWN,
}

/**
 * [error]의 원인을 고른다.
 *
 * @param isLocalOperation 서버를 거치지 않는 작업(게스트의 로컬 삭제 등)이면 true.
 *   네트워크가 아닌 예외를 기기 쪽 문제로 본다.
 */
fun classifyFailure(error: Throwable, isLocalOperation: Boolean = false): FailureReason = when {
    error is ApiHttpException && error.code == REVIEWER_READ_ONLY_CODE -> FailureReason.READ_ONLY
    error is ApiHttpException && error.status == 401 -> FailureReason.UNAUTHORIZED
    error is ApiHttpException -> FailureReason.SERVER
    // Ktor 3 의 연결 실패·타임아웃(HttpRequestTimeoutException 포함)은 모두 kotlinx.io.IOException 이다.
    // JVM/Android 에서는 java.io.IOException(UnknownHostException, ConnectException 등)과 같은 타입이다.
    error is kotlinx.io.IOException -> FailureReason.NETWORK
    isLocalOperation -> FailureReason.LOCAL
    else -> FailureReason.UNKNOWN
}
