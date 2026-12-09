package com.somniwave.app.controller_new

import com.somniwave.app.config.ReviewerProperties
import com.somniwave.app.data.remote.dto.response.AppConfigResponse
import org.springframework.http.CacheControl
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * 앱 원격 설정(`GET /api/v1/app-config`, 인증 불필요).
 *
 * `enableReviewerLogin` 은 앱이 온보딩에서 심사관 로그인 팝업(3번 탭)을 열지 정한다. 값은 서버 env
 * `REVIEWER_LOGIN_ENABLED` 에서 오며, 서버의 `/auth/reviewer` 도 같은 값으로 막는다(앱만 믿지 않는다).
 */
@RestController
@RequestMapping("/api/v1")
class AppConfigController(
    private val reviewerProperties: ReviewerProperties,
) {
    @GetMapping("/app-config")
    fun appConfig(): ResponseEntity<AppConfigResponse> =
        ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(AppConfigResponse(enableReviewerLogin = reviewerProperties.isEnabled()))
}
