package com.soundsleeper.app.exception

/** 구독 검증 실패 종류. SubscriptionController가 종류별 HTTP 상태코드로 바꾼다. */
sealed class BillingException(message: String, cause: Throwable? = null) : RuntimeException(message, cause) {
    /** Play가 모르는 구매 토큰(위조·다른 앱·테스트 환경 불일치). 400. */
    class InvalidToken(cause: Throwable) : BillingException("Invalid or unrecognized purchase token", cause)
    /** 토큰이 요청한 상품의 것이 아니다. 400. */
    class ProductMismatch : BillingException("Purchase token does not match the requested product")
    /** 이미 다른 계정에 묶인 구매 토큰. 409. */
    class TokenAlreadyBound : BillingException("Purchase token is already bound to another account")
    /** 만료된 구독. 410. */
    class Expired : BillingException("Subscription purchase is expired")
}