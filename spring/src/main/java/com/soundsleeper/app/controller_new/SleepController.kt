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

@RestController
@RequestMapping("/api/sleep-session")
class SleepController(
    private val sleepService: SleepService
) {
    @DeleteMapping("/{sessionId}")
    fun deleteSession(
        @PathVariable sessionId: Long
    ): ResponseEntity<Unit> {
        sleepService.delete(sessionId)
        return ResponseEntity.noContent().build()
    }

    /** 앱 "데이터 초기화" — 로그인은 유지한 채 이 계정의 수면 기록만 전부 지운다. */
    @DeleteMapping("/reset")
    fun resetMySessions(
        @AuthenticationPrincipal principal: User?
    ): ResponseEntity<Unit> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        sleepService.deleteAllForUser(principal.username.toLong())
        return ResponseEntity.noContent().build()
    }
}