package com.soundsleeper.app.platform

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Firebase Analytics로 보내는 [AnalyticsTracker].
 *
 * 디버그 빌드도 수집은 켜 두되(DebugView로 이벤트 순서를 확인해야 하므로) `build_type`
 * 사용자 속성을 달아 콘솔에서 걸러낼 수 있게 한다.
 */
class FirebaseAnalyticsTracker(
    context: Context,
    isDebug: Boolean,
) : AnalyticsTracker {

    private val firebase = FirebaseAnalytics.getInstance(context)

    init {
        firebase.setUserProperty("build_type", if (isDebug) "debug" else "release")
    }

    override fun track(event: AnalyticsEvent) {
        val bundle = Bundle().apply {
            event.params.forEach { (key, value) -> putString(key, value) }
        }
        firebase.logEvent(event.name, bundle)
    }

    override fun setUserId(userId: String?) {
        // 이메일/닉네임 등 PII는 절대 쓰지 않는다 — User.userId(Long)의 문자열 표현만 사용한다.
        firebase.setUserId(userId)
    }
}
