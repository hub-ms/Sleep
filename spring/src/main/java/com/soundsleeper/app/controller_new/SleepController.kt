package com.soundsleeper.app.controller_new

import com.soundsleeper.app.service_new.SleepService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * 서버에 백업된 수면 기록 삭제 API.
 * 저장은 [SleepSessionSyncController](`POST /sleep/session`)가 담당한다.
 */
@RestController
@RequestMapping("/api/sleep-session")
class SleepController(
    private val sleepService: SleepService
) {
    /**
     * 앱 "데이터 초기화" — 로그인은 유지한 채 이 계정의 수면 기록만 전부 지운다.
     * `/{sessionId}`보다 먼저 선언해 "reset"이 세션 ID로 해석되지 않게 한다.
     */
    @DeleteMapping("/reset")
    fun resetMySessions(
        @AuthenticationPrincipal principal: User?
    ): ResponseEntity<Unit> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        sleepService.deleteAllForUser(principal.username.toLong())
        return ResponseEntity.noContent().build()
    }

    /**
     * 리포트 화면에서 지운 세션 하나를 서버에서도 지운다.
     * 본인 세션만 지울 수 있고, 서버에 없는 세션이어도 204를 돌려준다(멱등).
     */
    @DeleteMapping("/{sessionId}")
    fun deleteSession(
        @AuthenticationPrincipal principal: User?,
        @PathVariable sessionId: String,
    ): ResponseEntity<Unit> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        sleepService.delete(principal.username.toLong(), sessionId)
        return ResponseEntity.noContent().build()
    }
}
