package com.soundsleeper.app.controller_new

import com.fasterxml.jackson.databind.JsonNode
import com.soundsleeper.app.service_new.SleepSessionSyncService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

/**
 * 클라이언트(SleepSessionApi.saveSession)가 실제로 호출하는 세션 백업 엔드포인트.
 *
 * 클라이언트 Ktor HttpClient는 `defaultRequest { url(appConfig.baseUrl) }`로 베이스를
 * host 루트에 두고 "/sleep/session"(절대경로)으로 요청한다 — 그래서 이 경로는 기존
 * [SleepController]의 "/api/sleep-session" 프리픽스와 무관하게 정확히 이 경로여야 한다.
 * (그 컨트롤러는 클라이언트가 호출하지 않는 별개의 미완성 파이프라인이다.)
 *
 * 요청 바디는 타입으로 매핑하지 않고 [JsonNode]로 그대로 받는다 — 클라이언트 로컬 DB에
 * 이미 완성된 리포트가 있으므로 서버는 그 구조를 다시 만들 필요 없이 백업만 하면 되고,
 * kotlinx.serialization(클라이언트)과 Jackson(서버) 사이의 타입 변환(Duration, LocalDateTime 등)을
 * 일일이 맞출 필요도 없어진다.
 */
@RestController
class SleepSessionSyncController(
    private val sleepSessionSyncService: SleepSessionSyncService,
) {
    @PostMapping("/sleep/session")
    fun saveSession(
        @AuthenticationPrincipal principal: User?,
        @RequestBody body: JsonNode,
    ): ResponseEntity<Unit> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        sleepSessionSyncService.upsert(principal.username.toLong(), body)
        return ResponseEntity.ok().build()
    }
}
