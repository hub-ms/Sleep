package com.somniwave.app.controller_new

import com.fasterxml.jackson.core.JacksonException
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.somniwave.app.service_new.SleepSessionSyncService
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 클라이언트(SleepSessionApi.saveSession)가 실제로 호출하는 세션 백업 엔드포인트.
 *
 * 클라이언트 Ktor HttpClient는 `defaultRequest { url(appConfig.baseUrl) }`로 베이스를
 * host 루트에 두고 "/sleep/session"(절대경로)으로 요청한다 — 그래서 이 경로는 삭제 API
 * [SleepController]의 "/api/sleep-session" 프리픽스와 무관하게 정확히 이 경로여야 한다.
 *
 * 요청 바디는 타입으로 매핑하지 않고 JSON 트리로 그대로 받는다 — 클라이언트 로컬 DB에
 * 이미 완성된 리포트가 있으므로 서버는 그 구조를 다시 만들 필요 없이 백업만 하면 되고,
 * kotlinx.serialization(클라이언트)과 Jackson(서버) 사이의 타입 변환(Duration, LocalDateTime 등)을
 * 일일이 맞출 필요도 없어진다.
 *
 * 바디를 문자열로 받아 Jackson 2로 직접 파싱한다. Spring Boot 4의 메시지 컨버터는 Jackson 3라서
 * `@RequestBody`에 Jackson 2의 JsonNode를 바로 쓰면 모든 요청이 500(InvalidDefinitionException)이 된다.
 */
@RestController
class SleepSessionSyncController(
    private val sleepSessionSyncService: SleepSessionSyncService,
) {
    private val objectMapper = jacksonObjectMapper()

    /** 세션 하나를 (사용자, sessionId) 기준으로 upsert한다. 더 오래된 업로드는 무시된다. */
    @PostMapping("/sleep/session")
    fun saveSession(
        @AuthenticationPrincipal principal: User?,
        @RequestBody rawBody: String,
    ): ResponseEntity<Unit> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        val body = try {
            objectMapper.readTree(rawBody)
        } catch (e: JacksonException) {
            throw IllegalArgumentException("세션 JSON을 읽을 수 없습니다", e)
        }
        sleepSessionSyncService.upsert(principal.username.toLong(), body)
        return ResponseEntity.ok().build()
    }

    /**
     * 백업한 세션을 페이지 단위로 돌려준다. 앱이 다시 로그인했거나 로그인 수단을 바꿨을 때
     * 로컬 DB를 서버 기록으로 채우는 데 쓴다. 본인(userId) 기록만 읽는다.
     */
    @GetMapping("/sleep/sessions", produces = [MediaType.APPLICATION_JSON_VALUE])
    fun listSessions(
        @AuthenticationPrincipal principal: User?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "50") size: Int,
    ): ResponseEntity<String> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        return ResponseEntity.ok(sleepSessionSyncService.listPage(principal.username.toLong(), page, size))
    }
}
