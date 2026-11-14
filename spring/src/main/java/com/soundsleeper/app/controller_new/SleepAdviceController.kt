package com.soundsleeper.app.controller_new

import com.soundsleeper.app.dto_new.request.SleepAdviceRequest
import com.soundsleeper.app.dto_new.response.SleepAdviceResponse
import com.soundsleeper.app.service_new.SleepAdviceService
import com.soundsleeper.app.service_new.UserService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/sleep-advice")
class SleepAdviceController(
    private val sleepAdviceService: SleepAdviceService,
    private val userService: UserService,
) {
    @PostMapping
    fun generate(
        @AuthenticationPrincipal principal: User?,
        @RequestBody request: SleepAdviceRequest
    ): ResponseEntity<SleepAdviceResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        val isPremium = userService.isPremium(principal.username.toLong())
        return ResponseEntity.ok(sleepAdviceService.generate(request, isPremium))
    }
}
