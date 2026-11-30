package com.soundsleeper.app.controller_new

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** 스토어 최신 앱 버전 API(`GET /api/v1/version/latest`, 인증 불필요). 값은 설정 `app.version.latest`. */
@RestController
@RequestMapping("/api/v1/version")
class VersionController(
    @Value($$"${app.version.latest}")
    private val latestVersion: String
) {
    /** `{"version": "x.y.z"}` 형태로 최신 버전을 돌려준다. 앱이 자기 버전과 비교해 업데이트 안내를 띄운다. */
    @GetMapping("/latest")
    fun getLatestVersion(): ResponseEntity<Map<String, String>> {
        // 클라이언트 DTO 형태와 정확히 일치하도록 {"version": "1.2.0"} 맵으로 리턴합니다.
        return ResponseEntity.ok(mapOf("version" to latestVersion))
    }
}

