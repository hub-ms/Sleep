package com.soundsleeper.app.util

import io.github.aakira.napier.Napier
import io.github.aakira.napier.DebugAntilog

/** Napier 로거 초기화. 디버그 빌드에서만 콘솔 출력을 켠다(release는 Crashlytics만 쓴다). */
object AppLogger {
    private var isPlanted = false

    /** 앱 시작 시 한 번 호출한다. 두 번째 호출부터는 무시한다. */
    fun plant(isDebug: Boolean) {
        if (isPlanted) return
        // release 에서 켜면 Napier.e/w/i 가 토큰·오류 바디를 logcat 에 남긴다(proguard 는 v/d 만 지운다).
        if (isDebug) Napier.base(DebugAntilog())
        isPlanted = true
    }
}
