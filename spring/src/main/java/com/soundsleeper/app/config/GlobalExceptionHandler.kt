package com.soundsleeper.app.config

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

// 컨트롤러별 @ExceptionHandler가 없는 경로(SleepSessionSyncController, SleepAdviceController,
// VersionController 등)에서 예상 못한 예외가 나면 Spring 기본 처리(바디 없는 500/403)로 떨어져
// 클라이언트가 원인을 전혀 알 수 없었다. 여기서 최소한의 일관된 JSON 바디를 보장한다.
// 컨트롤러 안에 더 구체적인 @ExceptionHandler(예: SubscriptionController의 BillingException)가
// 있으면 Spring이 그걸 먼저 매칭하므로 기존 동작은 그대로 유지된다.
@RestControllerAdvice
class GlobalExceptionHandler {
    private val log = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleIllegalArgument(e: IllegalArgumentException): ResponseEntity<Map<String, String>> {
        log.warn("잘못된 요청: ${e.message}")
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(mapOf("error" to "IllegalArgumentException", "message" to (e.message ?: "")))
    }

    @ExceptionHandler(IllegalStateException::class)
    fun handleIllegalState(e: IllegalStateException): ResponseEntity<Map<String, String>> {
        log.error("처리 실패: ${e.message}", e)
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(mapOf("error" to "IllegalStateException", "message" to (e.message ?: "")))
    }

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(e: Exception): ResponseEntity<Map<String, String>> {
        log.error("처리되지 않은 예외: ${e.message}", e)
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(mapOf("error" to (e::class.simpleName ?: "Exception"), "message" to (e.message ?: "")))
    }
}
