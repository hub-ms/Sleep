package com.soundsleeper.app

/** 빌드 설정에서 주입되는 앱 전역 값(서버 주소, 외부 서비스 키, 디버그 여부, 버전, 내부 테스트용 mock 모델 허용). */
data class AppConfig(
    val baseUrl: String,
    val googleOAuthClientId: String,
    val kakaoChannelPublicId: String,
    val revenueCatApiKey: String,
    val isDebug: Boolean,
    val versionName: String,
    /** 내부테스트 전용 안전장치. local.properties의 allow.mock.model.release로만 켜진다 —
     * 정식 출시 빌드에서는 반드시 false여야 한다. */
    val allowMockModelInRelease: Boolean = false,
    /** 스토어 심사 계정. local.properties 의 reviewer.email / reviewer.password 로만 들어온다. */
    val reviewerEmail: String = "",
    val reviewerPassword: String = "",
    /** 출시 범위에서 숨긴 기능 스위치. 빌드 설정 feature.* 로만 켜진다. */
    val features: LaunchFeatures = LaunchFeatures(),
) {
    /** 둘 다 있을 때만 로그인 화면 3탭 심사 로그인을 켠다. 키 없이 만든 빌드에는 기능이 아예 없다. */
    val reviewerQuickLoginEnabled: Boolean
        get() = reviewerEmail.isNotBlank() && reviewerPassword.isNotBlank()

    // data class 기본 toString 이 비밀번호를 로그로 흘리지 않게 가린다.
    override fun toString(): String =
        "AppConfig(baseUrl=$baseUrl, isDebug=$isDebug, versionName=$versionName, " +
            "allowMockModelInRelease=$allowMockModelInRelease, reviewerQuickLoginEnabled=$reviewerQuickLoginEnabled, features=$features)"
}

/**
 * 12/10 출시에서 숨긴 기능들. 기본값 false = 숨김.
 * - [aiAdvice]: 리포트 조언을 서버 LLM(국외 AI 사업자)에 요청. 끄면 기기 규칙 문구만 쓴다.
 * - [adaptiveBrainwave]: 실시간 수면 단계에 맞춰 뇌파를 자동으로 바꾸는 기능. 끄면 고정 프리셋만 제공한다.
 * - [smartAlarm]: 기상 전 창에서 얕은 잠일 때 알람을 미리 울리는 기능. 끄면 정시 알람만 울린다.
 * - [trialReminder]: 체험 종료 2일 전 로컬 알림.
 */
data class LaunchFeatures(
    val aiAdvice: Boolean = false,
    val adaptiveBrainwave: Boolean = false,
    val smartAlarm: Boolean = false,
    val trialReminder: Boolean = false,
)
