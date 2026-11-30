package com.soundsleeper.app.data.preferences

import com.russhwolf.settings.MapSettings
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.util.PreferencesKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppPreferencesManagerTest {

    private val settings = MapSettings()
    private val manager = AppPreferencesManager(settings)

    @Test
    fun `저장한 로그인 수단을 다시 읽는다`() {
        manager.saveProvider(AuthProvider.GOOGLE)

        assertEquals(AuthProvider.GOOGLE, manager.getProvider())
    }

    @Test
    fun `소문자로 저장된 옛 값도 읽고 모르는 값은 null로 본다`() {
        settings.putString(PreferencesKeys.Auth.SOCIAL_PROVIDER, "kakao")
        assertEquals(AuthProvider.KAKAO, manager.getProvider())

        settings.putString(PreferencesKeys.Auth.SOCIAL_PROVIDER, "APPLE")
        assertNull(manager.getProvider())
    }

    @Test
    fun `가입 직후 페이월 플래그를 저장한다`() {
        manager.saveSignupFlag(true)

        assertTrue(settings.getBoolean(PreferencesKeys.App.PENDING_SIGNUP_PAYWALL, false))
    }

    @Test
    fun `로컬 사용자 데이터를 초기화하면 로그인 수단을 지우고 첫 실행 표시를 끈다`() {
        manager.saveProvider(AuthProvider.KAKAO)
        settings.putBoolean(PreferencesKeys.App.FIRST_LAUNCH, true)

        manager.resetLocalUserData()

        assertNull(manager.getProvider())
        assertFalse(settings.getBoolean(PreferencesKeys.App.FIRST_LAUNCH, true))
    }
}
