package com.soundsleeper.app.platform

/**
 * RevenueCat 대시보드 상 구매 기록을 앱 사용자별로 정리하기 위한 식별 브릿지.
 * 서버 측 영수증 검증(billing 관련 API 호출)에는 영향이 없다 — RevenueCat 쪽 기록 정리용.
 */
expect class PurchaseIdentityManager {
    /** 결제 SDK에 앱 사용자 ID를 알려 구매를 이 계정에 묶는다(로그인 직후). */
    fun identify(userId: String)
    /** 결제 SDK의 사용자 식별을 지운다(로그아웃·탈퇴 시). */
    fun reset()
}
