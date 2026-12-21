package com.somniwave.app.ui.setting

import com.somniwave.app.domain.model.EarlyBirdOffer
/** 마이페이지(설정) 화면의 MVI 계약. */
object SettingContract {
    /** 앱 버전과 최신 버전 확인 상태. */
    data class State(
        val currentVersion: String = "",
        val latestVersion: String? = null,
        val isLatestVersion: Boolean = true,
        val isCheckingVersion: Boolean = false,
        /** 24시간 얼리버드 창. null 이면 배너를 띄우지 않는다. */
        val earlyBird: EarlyBirdOffer? = null,
    )
    /** 설정 화면의 사용자 동작. */
    sealed class Intent {
        /** 서버의 최신 버전과 비교한다(앱 정보 화면 진입 시). */
        data object CheckLatestVersion : Intent()

        /** 스토어 리뷰 페이지로 간다. */
        data object ClickReview : Intent()

        /** 무료 사용자가 구독하기를 눌렀다(페이월로). */
        data object ClickSubscribe : Intent()

        /** 구독자가 구독 관리를 눌렀다(Play 구독 관리로). */
        data object ClickManageSubscription : Intent()

        /** 업데이트가 있으면 스토어 앱 페이지를 연다. */
        data object OpenStorePage : Intent()

        /** 서버에서 구독 상태를 다시 받아 프리미엄 표시를 맞춘다(화면 진입 시). */
        data object RefreshSubscriptionStatus : Intent()

        /** 24시간 얼리버드 창을 서버에 묻는다(게스트는 이 기기의 창). */
        data class LoadEarlyBirdStatus(val isGuest: Boolean) : Intent()

    }
    /** 화면 이동 같은 일회성 결과. */
    sealed class Effect {
        /** 스토어 리뷰 페이지를 연다. */
        data object NavigateToReview : Effect()
        /** 페이월로 간다. */
        data object NavigateToPaywall : Effect()
        /** Play 구독 관리 페이지를 연다. [productId] 가 있으면 그 구독 상세로 바로 간다. */
        data class NavigateToSubscriptionManage(val productId: String?) : Effect()
        /** 스토어 앱 페이지를 연다. */
        data object NavigateToStorePage : Effect()
        /** 이 기기 Play 계정에서 구독을 찾지 못했다. 안내한 뒤 Play 구독 목록으로 보낸다. */
        data object ShowSubscriptionNotOnThisAccount : Effect()
    }
}
