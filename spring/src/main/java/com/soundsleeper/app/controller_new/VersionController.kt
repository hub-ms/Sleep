package com.soundsleeper.app.controller_new

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/version")
class VersionController(
    @Value($$"${app.version.latest}")
    private val latestVersion: String
) {
    @GetMapping("/latest")
    fun getLatestVersion(): ResponseEntity<Map<String, String>> {
        // 클라이언트 DTO 형태와 정확히 일치하도록 {"version": "1.2.0"} 맵으로 리턴합니다.
        return ResponseEntity.ok(mapOf("version" to latestVersion))
    }
}

