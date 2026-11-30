package com.soundsleeper.app.util

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppVersionTest {
    @Test
    fun `서버 버전이 더 높을 때만 업데이트 가능`() {
        assertTrue(AppVersion.isUpdateAvailable(latest = "1.0.1", current = "1.0.0"))
        assertTrue(AppVersion.isUpdateAvailable(latest = "1.10.0", current = "1.9.3"))
        assertFalse(AppVersion.isUpdateAvailable(latest = "1.0.0", current = "1.0.0"))
        // 앱이 서버 값보다 새 버전이면(서버 설정이 늦게 갱신된 경우) 최신으로 본다.
        assertFalse(AppVersion.isUpdateAvailable(latest = "1.0.0", current = "1.2.0"))
    }

    @Test
    fun `접미사와 자리수 차이는 무시한다`() {
        assertFalse(AppVersion.isUpdateAvailable(latest = "1.2", current = "1.2.0-debug"))
        assertTrue(AppVersion.isUpdateAvailable(latest = "v1.3", current = "1.2.9"))
    }

    @Test
    fun `조회 실패나 빈 값이면 업데이트 안내를 하지 않는다`() {
        assertFalse(AppVersion.isUpdateAvailable(latest = null, current = "1.0.0"))
        assertFalse(AppVersion.isUpdateAvailable(latest = "", current = "1.0.0"))
    }
}
