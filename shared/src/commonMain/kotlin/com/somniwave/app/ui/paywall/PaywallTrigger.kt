package com.somniwave.app.ui.paywall

/**
 * 페이월을 띄운 지점. `paywall_view` 이벤트의 trigger 값이 되어, 어느 유도가 구독으로
 * 이어지는지 비교하는 데 쓴다. [value]는 분석 데이터에 남는 값이라 바꾸지 않는다.
 */
enum class PaywallTrigger(val value: String) {
    /** 가입 직후 자동으로 띄움. */
    SIGN_UP("sign_up"),

    /** 잠긴 프리미엄 음원·설정을 눌렀다. */
    LOCKED_MUSIC("locked_music"),

    /** 리포트의 잠긴 월간 요약·장기 추세에서 업그레이드를 눌렀다. */
    REPORT_UPGRADE("report_upgrade"),

    /** 수면 설정의 잠긴 스마트 알람을 눌렀다. */
    SMART_ALARM("smart_alarm"),

    /** 마이페이지의 프리미엄 구독 메뉴. */
    MY_PAGE("my_page"),

    /** 그 밖의 경로. */
    OTHER("other"),
}
