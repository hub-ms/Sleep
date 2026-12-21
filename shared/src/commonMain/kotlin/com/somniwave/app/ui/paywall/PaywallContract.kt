package com.somniwave.app.ui.paywall

import com.somniwave.app.domain.model.BillingProductDetails
import com.somniwave.app.domain.model.EarlyBirdOffer

/** 페이월(구독 화면)의 MVI 계약. */
object PaywallContract {
    /** 상품 목록, 고른 요금제, 구매·복원 진행 상태, 게스트·프리미엄 여부, 오류 문구. */
    data class State(
        val isLoading: Boolean = true,
        val products: List<BillingProductDetails> = emptyList(),
        /** 선택된 카드의 [BillingProductDetails.planId]. 월간·연간은 productId 가
         *  같으므로 productId 로는 둘을 구분할 수 없다. */
        val selectedPlanId: String = "",
        val isPurchasing: Boolean = false,
        val isRestoring: Boolean = false,
        val isPremium: Boolean = false,
        val isGuest: Boolean = false,
        /** 24시간 얼리버드 창. null 이면 배너도 얼리버드 카드도 없다(정가 페이월). */
        val earlyBird: EarlyBirdOffer? = null,
        /** 얼리버드 1년 기간이 끝난 사용자에게 한 번 표시하는 안내 팝업. */
        val earlyBirdExpired: Boolean = false,
        val errorMessage: String? = null,
    )

    /** 페이월의 사용자 동작. */
    sealed class Intent {
        /** 상품과 사용자 상태를 불러온다. */
        object LoadPaywall : Intent()
        /** 화면이 열렸다. 어느 지점에서 띄웠는지 분석에 남긴다(열릴 때 한 번). */
        data class Viewed(val trigger: PaywallTrigger) : Intent()
        /** 요금제를 고른다. */
        data class SelectPlan(val planId: String) : Intent()
        /** 고른 요금제로 결제한다(게스트면 로그인 요구). */
        object SubscribeClicked : Intent()
        /** 기기에 남은 구매로 구독을 복원한다. */
        object RestoreClicked : Intent()
        /** 오류 문구를 닫는다. */
        object DismissError : Intent()
        /** 얼리버드 기간 종료 안내를 닫는다. */
        object DismissEarlyBirdExpired : Intent()
    }

    /** 페이월의 일회성 결과. */
    sealed class Effect {
        /** 구독이 끝나 페이월을 닫는다. */
        object NavigateBack : Effect()
        /** 결제하려면 로그인해야 한다. */
        object RequireLogin : Effect()
        /** 짧은 안내를 띄운다. */
        data class ShowToast(val message: String) : Effect()
    }
}
