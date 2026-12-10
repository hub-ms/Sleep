package com.somniwave.app.platform

import androidx.compose.runtime.Composable

/**
 * 스토어로 나가는 링크.
 *
 * 예전에는 웹 주소(play.google.com/...)를 브라우저로 열었다. 그러면
 * - 리뷰: Play 앱이 아니라 웹이 열리고, 패키지 이름이 하드코딩이라 다른 앱 ID 빌드에서는 "항목을 찾을 수 없음"이 떴다.
 * - 구독 해지: 상품 ID(sku) 없이 열어 구독 목록 첫 화면만 보였다.
 * Android 는 Play 앱 인텐트(market://)를 먼저 쓰고, 실패하면 웹 주소로 연다. 패키지 이름은 실행 중인 앱에서 읽는다.
 */
interface StoreLauncher {
    /** 앱 상세(리뷰 작성·업데이트) 페이지. */
    fun openListing()

    /**
     * 앱 안에서 Play 리뷰 창을 띄운다. 띄울 수 없으면(할당량 소진, Play 미설치 등) [openListing] 으로 넘어간다.
     * 출시 전(내부 테스트)에는 스토어 상세 페이지가 없어 [openListing] 이 "항목을 찾을 수 없음"을 띄웠다.
     */
    fun requestReview()

    /** Play 정기 결제 관리. [productId] 가 있으면 해당 구독 상세로 바로 간다. */
    fun openSubscriptions(productId: String?)
}

@Composable
expect fun rememberStoreLauncher(): StoreLauncher
