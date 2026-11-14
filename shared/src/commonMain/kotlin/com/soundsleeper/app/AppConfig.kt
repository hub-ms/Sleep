package com.soundsleeper.app

data class AppConfig(
    val baseUrl: String,
    val googleOAuthClientId: String,
    val kakaoChannelPublicId: String,
    val revenueCatApiKey: String,
    val isDebug: Boolean,
    val versionName: String,
)