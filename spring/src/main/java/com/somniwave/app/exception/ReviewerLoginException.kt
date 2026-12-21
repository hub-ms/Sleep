package com.somniwave.app.exception

/** 심사관 로그인 실패 사유. [AuthController] 가 상태 코드로 바꾼다. */
sealed class ReviewerLoginException(message: String) : RuntimeException(message) {
    /** 플래그가 꺼져 있거나 설정이 비어 있음 → 404(기능이 없는 것처럼 보이게 한다). */
    class Disabled : ReviewerLoginException("Not found")

    /** 이메일·비밀번호가 틀리거나 Firebase 계정이 사용 중지됨 → 401. 원인은 구분해 알려 주지 않는다. */
    class Failed : ReviewerLoginException("Invalid credentials")

    /** 짧은 시간에 실패가 너무 많음 → 429. */
    class RateLimited : ReviewerLoginException("Too many attempts")
}
