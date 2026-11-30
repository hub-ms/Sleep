package com.soundsleeper.app.data.preferences

import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.util.PreferencesKeys.App.FIRST_LAUNCH
import com.soundsleeper.app.util.PreferencesKeys.App.PENDING_SIGNUP_PAYWALL
import com.soundsleeper.app.util.PreferencesKeys.Auth.SOCIAL_PROVIDER

/** 로그인 수단·가입 직후 표시처럼 계정과 엮인 작은 설정 값 관리자. */
class AppPreferencesManager(
    private val settings: ObservableSettings
) {
    /** 마지막으로 로그인한 수단(모르는 값이면 null). */
    fun getProvider(): AuthProvider? =
        settings.getStringOrNull(SOCIAL_PROVIDER)?.toAuthProvider()
    /** 로그인한 수단을 저장한다. */
    fun saveProvider(
        provider: AuthProvider
    ) {
        settings.putString(
            SOCIAL_PROVIDER,
            provider.name
        )
    }
    /** 가입 직후 페이월을 띄울지 저장한다. */
    fun saveSignupFlag(
        isNewUser: Boolean
    ) {
        settings.putBoolean(
            PENDING_SIGNUP_PAYWALL,
            isNewUser
        )
    }
    /** 로그인 수단을 지우고 첫 실행 표시를 끈다(데이터 초기화). */
    fun resetLocalUserData() {
        settings.remove(SOCIAL_PROVIDER)
        settings.putBoolean(FIRST_LAUNCH, false)
    }
    /** 대소문자 상관없이 provider 이름을 읽는다. 모르는 값이면 null. */
    fun String?.toAuthProvider(): AuthProvider? = runCatching {
        AuthProvider.valueOf(
            this.orEmpty().uppercase()
        )
    }.getOrNull()
}