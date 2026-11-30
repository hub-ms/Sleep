package com.soundsleeper.app.platform

/**
 * 제품 분석 SDK(Firebase Analytics 등)에 대한 공통 계약.
 *
 * [CrashReporter]와 같은 원칙: 이메일·닉네임 등 PII는 절대 넘기지 않는다. 사용자 식별은
 * opaque userId(Long의 문자열)만 쓰고, 이벤트 파라미터에도 개인정보를 싣지 않는다.
 */
interface AnalyticsTracker {
    /** 이벤트 하나를 기록한다. */
    fun track(event: AnalyticsEvent)

    /** 로그인 시 opaque userId를, 로그아웃/만료 시 null을 넘긴다. */
    fun setUserId(userId: String?)
}

/** 테스트나 분석 SDK가 없는 플랫폼에서 쓰는 빈 구현. */
object NoOpAnalyticsTracker : AnalyticsTracker {
    override fun track(event: AnalyticsEvent) = Unit
    override fun setUserId(userId: String?) = Unit
}

/**
 * 가입·구독 퍼널 이벤트. 이름은 Firebase 콘솔에서 퍼널을 만들 때 그대로 쓰이므로 바꾸지
 * 않는다(바꾸면 이전 데이터와 이어지지 않는다). `sign_up`·`login`은 Firebase 권장 이벤트 이름이다.
 *
 * 퍼널: onboarding_complete → sign_up → paywall_view → subscribe_click → subscription_start
 */
sealed class AnalyticsEvent(val name: String, val params: Map<String, String> = emptyMap()) {

    /** 온보딩을 끝냈다(설문 완료 또는 건너뛰기). */
    data class OnboardingComplete(val skipped: Boolean) :
        AnalyticsEvent("onboarding_complete", mapOf("skipped" to skipped.toString()))

    /** 소셜 로그인 성공. 신규 가입이면 `sign_up`, 기존 회원이면 `login`. */
    data class Login(val method: String, val isNewUser: Boolean) :
        AnalyticsEvent(if (isNewUser) "sign_up" else "login", mapOf("method" to method))

    /** 페이월을 봤다. [trigger]로 어느 지점의 유도가 전환되는지 비교한다. */
    data class PaywallView(val trigger: String) :
        AnalyticsEvent("paywall_view", mapOf("trigger" to trigger))

    /** 구독 버튼을 눌렀다(Play 결제창 진입). */
    data class SubscribeClick(val billingPeriod: String, val hasTrial: Boolean) :
        AnalyticsEvent(
            "subscribe_click",
            mapOf("billing_period" to billingPeriod, "has_trial" to hasTrial.toString()),
        )

    /**
     * 서버 검증까지 끝나 구독이 시작됐다. Play 결제 자체는 Firebase가 `in_app_purchase`로
     * 자동 수집하지만, 무료체험 시작인지와 얼리버드 코호트인지는 거기 없어서 따로 남긴다.
     */
    data class SubscriptionStart(
        val billingPeriod: String,
        val hasTrial: Boolean,
        val earlyBird: Boolean,
    ) : AnalyticsEvent(
        "subscription_start",
        mapOf(
            "billing_period" to billingPeriod,
            "has_trial" to hasTrial.toString(),
            "early_bird" to earlyBird.toString(),
        ),
    )

    /** 구매 복원으로 프리미엄을 되찾았다. */
    data object RestoreSuccess : AnalyticsEvent("restore_success")
}
