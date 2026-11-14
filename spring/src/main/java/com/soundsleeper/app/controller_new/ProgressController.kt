package com.soundsleeper.app.controller_new

import com.soundsleeper.app.dto_new.response.ProgressResponse
import com.soundsleeper.app.service_new.ProgressService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate
import java.time.ZoneId

/**
 * 밤하늘 별자리(별 적립)/스트릭 조회. SecurityConfig 에 별도 permitAll 이 없어
 * anyRequest().authenticated() 에 걸린다(다른 인증 필요 컨트롤러와 동일).
 *
 * "오늘"은 서버 시간대가 아니라 기기 시간대 기준이어야 하므로 localDate/zoneId 를
 * 클라이언트가 함께 보낸다(ProgressViewModel.today() 와 같은 전제).
 */
@RestController
@RequestMapping("/api/progress")
class ProgressController(
    private val progressService: ProgressService,
) {
    @GetMapping
    fun getProgress(
        @AuthenticationPrincipal principal: User?,
        @RequestParam localDate: LocalDate,
        @RequestParam zoneId: String,
    ): ResponseEntity<ProgressResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        return ResponseEntity.ok(
            progressService.getProgress(principal.username.toLong(), localDate, ZoneId.of(zoneId))
        )
    }
}
