package com.soundsleeper.app.config

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.resource.NoResourceFoundException

// 컨트롤러별 @ExceptionHandler가 없는 경로(SleepSessionSyncController, SleepAdviceController,
// VersionController 등)에서 예상 못한 예외가 나면 Spring 기본 처리(바디 없는 500/403)로 떨어져
// 클라이언트가 원인을 전혀 알 수 없었다. 여기서 최소한의 일관된 JSON 바디를 보장한다.
// 컨트롤러 안에 더 구체적인 @ExceptionHandler(예: SubscriptionController의 BillingException)가
// 있으면 Spring이 그걸 먼저 매칭하므로 기존 동작은 그대로 유지된다.
//
// 🐛 버그 수정: 아래 handleUnexpected(Exception::class)가 Spring이 원래 자동으로 4xx/404로
// 처리하던 예외(타입 안 맞는 경로변수, 깨진 JSON 바디, 필수 파라미터 누락, 미매칭 경로 등)까지
// 전부 가로채 500으로 바꿔 버렸다. 실측: DELETE /sleep/abc(숫자 아닌 sessionId), 빈/깨진 JSON
// 바디의 POST /sleep/session 모두 500(정상은 400)이었다. 클라이언트 실수와 진짜 서버 장애가
// 모니터링에서 구분이 안 됐다. Spring이 원래 매핑하던 상태코드를 되살린다.
@RestControllerAdvice
class GlobalExceptionHandler {
    private val log = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    /** 요청 값이 규칙에 맞지 않을 때(require 실패 등) 400과 사유를 돌려준다. */
    @ExceptionHandler(IllegalArgumentException::class)
    fun handleIllegalArgument(e: IllegalArgumentException): ResponseEntity<Map<String, String>> {
        log.warn("잘못된 요청: ${e.message}")
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(mapOf("error" to "IllegalArgumentException", "message" to (e.message ?: "")))
    }

    /** 서버 쪽 상태 때문에 처리하지 못했을 때(check 실패 등) 500과 사유를 돌려준다. */
    @ExceptionHandler(IllegalStateException::class)
    fun handleIllegalState(e: IllegalStateException): ResponseEntity<Map<String, String>> {
        log.error("처리 실패: ${e.message}", e)
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(mapOf("error" to "IllegalStateException", "message" to (e.message ?: "")))
    }

    @ExceptionHandler(
        MethodArgumentTypeMismatchException::class,
        HttpMessageNotReadableException::class,
        MissingServletRequestParameterException::class,
        MethodArgumentNotValidException::class,
    )
    /** 경로 변수 타입 불일치·깨진 JSON·필수 파라미터 누락·검증 실패를 Spring 기본값처럼 400으로 돌려준다. */
    fun handleBadRequest(e: Exception): ResponseEntity<Map<String, String>> {
        log.warn("잘못된 요청 형식: ${e.message}")
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(mapOf("error" to (e::class.simpleName ?: "Exception"), "message" to (e.message ?: "")))
    }

    /** 매핑되지 않은 경로는 404로 돌려준다(아래 handleUnexpected가 500으로 삼키지 않도록). */
    @ExceptionHandler(NoResourceFoundException::class)
    fun handleNotFound(e: NoResourceFoundException): ResponseEntity<Map<String, String>> {
        log.warn("미매칭 경로: ${e.message}")
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(mapOf("error" to "NotFound", "message" to (e.message ?: "")))
    }

    /** 지원하지 않는 HTTP 메서드는 405로 돌려준다. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun handleMethodNotAllowed(e: HttpRequestMethodNotSupportedException): ResponseEntity<Map<String, String>> {
        log.warn("허용되지 않은 메서드: ${e.message}")
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
            .body(mapOf("error" to "MethodNotAllowed", "message" to (e.message ?: "")))
    }

    /** 어디에서도 처리하지 않은 예외의 마지막 방어선. 로그를 남기고 일관된 JSON 본문의 500을 돌려준다. */
    @ExceptionHandler(Exception::class)
    fun handleUnexpected(e: Exception): ResponseEntity<Map<String, String>> {
        log.error("처리되지 않은 예외: ${e.message}", e)
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(mapOf("error" to (e::class.simpleName ?: "Exception"), "message" to (e.message ?: "")))
    }
}
