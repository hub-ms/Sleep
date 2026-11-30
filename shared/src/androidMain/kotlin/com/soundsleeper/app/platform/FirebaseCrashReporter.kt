package com.soundsleeper.app.platform

import com.google.firebase.crashlytics.FirebaseCrashlytics

/** Firebase Crashlytics로 보내는 [CrashReporter](release에서만 수집이 켜진다). */
class FirebaseCrashReporter : CrashReporter {
    override fun setUserId(userId: String?) {
        // 이메일/닉네임 등 PII는 절대 쓰지 않는다 — User.userId(Long)의 문자열 표현만 사용한다.
        FirebaseCrashlytics.getInstance().setUserId(userId.orEmpty())
    }
}
