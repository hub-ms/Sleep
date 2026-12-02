package com.soundsleeper.app.util

import org.slf4j.LoggerFactory

/**
 * Spring Boot 백엔드(Cloud Run)용 인증 시나리오(AUTH 항목) 로거 유틸리티. 서비스 코드에서 실제로 남기는 항목만 둔다.
 */
object AuthScenarioLogger {
    private val log = LoggerFactory.getLogger(AuthScenarioLogger::class.java)

    fun log(scenarioId: String, message: String, userId: Long? = null) {
        if (userId != null) {
            log.info("[{}] {} (userId={})", scenarioId, message, userId)
        } else {
            log.info("[{}] {}", scenarioId, message)
        }
    }

    // --- AUTH02 ---
    fun auth02_05(userId: Long? = null) = log("AUTH02-05", "소셜 사용자 식별 완료", userId)
    fun auth02_06(userId: Long? = null) = log("AUTH02-06", "로그인 토큰 검증 완료", userId)

    // --- AUTH04 ---
    fun auth04_05(userId: Long? = null) = log("AUTH04-05", "Refresh Token 삭제 및 폐기", userId)

    // --- AUTH05 ---
    fun auth05_03(userId: Long? = null) = log("AUTH05-03", "Refresh Token 자동 갱신", userId)

    // --- AUTH06 ---
    fun auth06_02(userId: Long? = null) = log("AUTH06-02", "잘못된 Refresh Token 감지", userId)
    fun auth06_03(userId: Long? = null) = log("AUTH06-03", "폐기된 Refresh Token 차단", userId)

    // --- AUTH11 ---
    fun auth11_04(userId: Long? = null) = log("AUTH11-04", "회원 탈퇴 완료", userId)
}
