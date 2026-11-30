package com.soundsleeper.app.controller_new

import com.soundsleeper.app.dto_new.request.SleepAdviceRequest
import com.soundsleeper.app.dto_new.response.SleepAdviceResponse
import com.soundsleeper.app.data.remote.dto.response.SleepBriefingResponse
import com.soundsleeper.app.service_new.SleepAdviceService
import com.soundsleeper.app.service_new.SleepBriefingService
import com.soundsleeper.app.service_new.UserService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** 수면 조언(LLM)과 위젯 브리핑(규칙 기반) API. */
@RestController
@RequestMapping("/api/sleep-advice")
class SleepAdviceController(
    private val sleepAdviceService: SleepAdviceService,
    private val sleepBriefingService: SleepBriefingService,
    private val userService: UserService,
) {
    /** 판정 결과(findings)로 LLM 수면 조언을 만든다. 프리미엄이면 상위 모델을 쓴다. */
    @PostMapping
    fun generate(
        @AuthenticationPrincipal principal: User?,
        @RequestBody request: SleepAdviceRequest
    ): ResponseEntity<SleepAdviceResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        val isPremium = userService.isPremium(principal.username.toLong())
        return ResponseEntity.ok(sleepAdviceService.generate(request, isPremium))
    }

    /** 홈 화면 위젯용 "어젯밤 한 줄 요약". 비로그인 401, 무료 사용자 403, 프리미엄은 최근 기록 요약을 받는다. */
    @GetMapping("/briefing")
    fun getBriefing(
        @AuthenticationPrincipal principal: User?
    ): ResponseEntity<SleepBriefingResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        val userId = principal.username.toLong()
        val isPremium = userService.isPremium(userId)
        if (!isPremium) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        }
        return ResponseEntity.ok(sleepBriefingService.latestBriefing(userId))
    }
}
