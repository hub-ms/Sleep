package com.soundsleeper.app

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
)