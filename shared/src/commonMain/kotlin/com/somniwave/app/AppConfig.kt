package com.somniwave.app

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
    /** 출시 범위에서 숨긴 기능 스위치. 빌드 설정 feature.* 로만 켜진다. */
    val features: LaunchFeatures = LaunchFeatures(),
    /** 디버그 빌드에서 프리미엄 화면 UI 확인용. debug 빌드 + debug.force.premium 일 때만 true. */
    val forcePremium: Boolean = false,
) {
    // data class 기본 toString 이 외부 서비스 키를 로그로 흘리지 않게 가린다.
    override fun toString(): String =
        "AppConfig(baseUrl=$baseUrl, isDebug=$isDebug, versionName=$versionName, " +
            "allowMockModelInRelease=$allowMockModelInRelease, features=$features, forcePremium=$forcePremium)"
}

/**
 * 출시 기능 킬 스위치. 빌드 플래그(feature.*)로 켜고 끈다.
 * - [smartAlarm]: 기상 전 창에서 얕은 잠일 때 알람을 미리 울리는 기능. 끄면 정시 알람만 울린다.
 *
 * 리포트 조언은 플래그 없이 항상 기기 규칙 문구다(2026-11-30, AI 조언 제거).
 */
data class LaunchFeatures(
    val smartAlarm: Boolean = true,
)
