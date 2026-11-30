package com.soundsleeper.app.util

import org.slf4j.LoggerFactory

/**
 * Spring Boot 백엔드(Cloud Run)용 인증 시나리오 67개 항목(AUTH01-01 ~ AUTH11-07) 로거 유틸리티.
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

    // --- AUTH01 ---
    fun auth01_01(userId: Long? = null) = log("AUTH01-01", "앱 최초 실행", userId)
    fun auth01_02(userId: Long? = null) = log("AUTH01-02", "비로그인 상태 확인", userId)
    fun auth01_03(userId: Long? = null) = log("AUTH01-03", "마이페이지 접근 (비로그인)", userId)
    fun auth01_04(userId: Long? = null) = log("AUTH01-04", "수면 기록 접근 (비로그인)", userId)
    fun auth01_05(userId: Long? = null) = log("AUTH01-05", "앱 재실행 (비로그인 상태)", userId)

    // --- AUTH02 ---
    fun auth02_01(userId: Long? = null) = log("AUTH02-01", "최초 소셜 로그인 요청", userId)
    fun auth02_02(userId: Long? = null) = log("AUTH02-02", "기존 계정 로그인 성공", userId)
    fun auth02_03(userId: Long? = null) = log("AUTH02-03", "서버 회원 생성 확인 (신규 가입)", userId)
    fun auth02_04(userId: Long? = null) = log("AUTH02-04", "중복 회원 생성 방지 (계정 통합/매핑)", userId)
    fun auth02_05(userId: Long? = null) = log("AUTH02-05", "소셜 사용자 식별 완료", userId)
    fun auth02_06(userId: Long? = null) = log("AUTH02-06", "로그인 토큰 검증 완료", userId)
    fun auth02_07(userId: Long? = null) = log("AUTH02-07", "사용자 정보 최초 설정", userId)
    fun auth02_08(userId: Long? = null) = log("AUTH02-08", "로그인 후 앱 복귀 완료", userId)

    // --- AUTH03 ---
    fun auth03_01(userId: Long? = null) = log("AUTH03-01", "앱 재실행 로그인 유지 (토큰 유효)", userId)
    fun auth03_02(userId: Long? = null) = log("AUTH03-02", "백그라운드에서 복귀", userId)
    fun auth03_03(userId: Long? = null) = log("AUTH03-03", "화면 잠금 후 복귀", userId)
    fun auth03_04(userId: Long? = null) = log("AUTH03-04", "앱 프로세스 종료 후 복구", userId)
    fun auth03_05(userId: Long? = null) = log("AUTH03-05", "사용자 정보 복원 완료", userId)

    // --- AUTH04 ---
    fun auth04_01(userId: Long? = null) = log("AUTH04-01", "로그인 상태 확인", userId)
    fun auth04_02(userId: Long? = null) = log("AUTH04-02", "로그아웃 실행", userId)
    fun auth04_03(userId: Long? = null) = log("AUTH04-03", "이전 화면 접근 차단", userId)
    fun auth04_04(userId: Long? = null) = log("AUTH04-04", "Access Token 삭제", userId)
    fun auth04_05(userId: Long? = null) = log("AUTH04-05", "Refresh Token 삭제 및 폐기", userId)
    fun auth04_06(userId: Long? = null) = log("AUTH04-06", "기존 토큰 API 차단", userId)
    fun auth04_07(userId: Long? = null) = log("AUTH04-07", "로그아웃 후 앱 재실행", userId)
    fun auth04_08(userId: Long? = null) = log("AUTH04-08", "토큰 재발급 차단", userId)
    fun auth04_09(userId: Long? = null) = log("AUTH04-09", "다른 계정 재로그인", userId)

    // --- AUTH05 ---
    fun auth05_01(userId: Long? = null) = log("AUTH05-01", "유효한 Access Token 사용", userId)
    fun auth05_02(userId: Long? = null) = log("AUTH05-02", "만료된 Access Token 감지 (401)", userId)
    fun auth05_03(userId: Long? = null) = log("AUTH05-03", "Refresh Token 자동 갱신", userId)
    fun auth05_04(userId: Long? = null) = log("AUTH05-04", "갱신 후 API 재호출 성공", userId)
    fun auth05_05(userId: Long? = null) = log("AUTH05-05", "동시 API 요청 중 만료 처리", userId)

    // --- AUTH06 ---
    fun auth06_01(userId: Long? = null) = log("AUTH06-01", "Refresh Token 만료", userId)
    fun auth06_02(userId: Long? = null) = log("AUTH06-02", "잘못된 Refresh Token 감지", userId)
    fun auth06_03(userId: Long? = null) = log("AUTH06-03", "폐기된 Refresh Token 차단", userId)
    fun auth06_04(userId: Long? = null) = log("AUTH06-04", "세션 만료 후 앱 복귀", userId)
    fun auth06_05(userId: Long? = null) = log("AUTH06-05", "세션 만료 후 재로그인", userId)

    // --- AUTH07 ---
    fun auth07_01(userId: Long? = null) = log("AUTH07-01", "로그인 중 인터넷 끊김", userId)
    fun auth07_02(userId: Long? = null) = log("AUTH07-02", "테스트 서버 응답 지연 (Timeout)", userId)
    fun auth07_03(userId: Long? = null) = log("AUTH07-03", "API 호출 중 네트워크 끊김", userId)
    fun auth07_04(userId: Long? = null) = log("AUTH07-04", "네트워크 복구 후 재시도", userId)
    fun auth07_05(userId: Long? = null) = log("AUTH07-05", "서버 500 오류 발생", userId)
    fun auth07_06(userId: Long? = null) = log("AUTH07-06", "중복 로그인 요청 방지", userId)

    // --- AUTH08 ---
    fun auth08_01(userId: Long? = null) = log("AUTH08-01", "소셜 로그인 취소", userId)
    fun auth08_02(userId: Long? = null) = log("AUTH08-02", "소셜 제공자 인증 실패", userId)
    fun auth08_03(userId: Long? = null) = log("AUTH08-03", "잘못된 인증 토큰", userId)
    fun auth08_04(userId: Long? = null) = log("AUTH08-04", "인증 토큰 재사용 거부", userId)
    fun auth08_05(userId: Long? = null) = log("AUTH08-05", "소셜 제공자 일시 장애 (503)", userId)

    // --- AUTH09 ---
    fun auth09_01(userId: Long? = null) = log("AUTH09-01", "기기 A 로그인", userId)
    fun auth09_02(userId: Long? = null) = log("AUTH09-02", "기기 B 동일 계정 로그인", userId)
    fun auth09_03(userId: Long? = null) = log("AUTH09-03", "양쪽 동시 API 호출", userId)
    fun auth09_04(userId: Long? = null) = log("AUTH09-04", "기기 A 로그아웃", userId)
    fun auth09_05(userId: Long? = null) = log("AUTH09-05", "동시 세션 만료 감지", userId)

    // --- AUTH10 ---
    fun auth10_01(userId: Long? = null) = log("AUTH10-01", "최초 소셜 계정 연결", userId)
    fun auth10_02(userId: Long? = null) = log("AUTH10-02", "추가 소셜 계정 연결", userId)
    fun auth10_03(userId: Long? = null) = log("AUTH10-03", "연결 계정 재확인", userId)
    fun auth10_04(userId: Long? = null) = log("AUTH10-04", "이미 다른 회원에 연결된 계정 차단", userId)
    fun auth10_05(userId: Long? = null) = log("AUTH10-05", "소셜 계정 연결 해제", userId)
    fun auth10_06(userId: Long? = null) = log("AUTH10-06", "마지막 로그인 수단 해제 차단", userId)
    fun auth10_07(userId: Long? = null) = log("AUTH10-07", "해제한 계정으로 재로그인", userId)

    // --- AUTH11 ---
    fun auth11_01(userId: Long? = null) = log("AUTH11-01", "회원 탈퇴 진입", userId)
    fun auth11_02(userId: Long? = null) = log("AUTH11-02", "탈퇴 본인 확인", userId)
    fun auth11_03(userId: Long? = null) = log("AUTH11-03", "탈퇴 취소", userId)
    fun auth11_04(userId: Long? = null) = log("AUTH11-04", "회원 탈퇴 완료", userId)
    fun auth11_05(userId: Long? = null) = log("AUTH11-05", "탈퇴 후 기존 토큰 접근 차단", userId)
    fun auth11_06(userId: Long? = null) = log("AUTH11-06", "탈퇴 후 재로그인", userId)
    fun auth11_07(userId: Long? = null) = log("AUTH11-07", "탈퇴 계정 데이터 확인", userId)
}
