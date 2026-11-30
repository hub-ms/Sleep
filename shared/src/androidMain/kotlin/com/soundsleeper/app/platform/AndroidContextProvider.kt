package com.soundsleeper.app.platform

import android.content.Context
import java.lang.ref.WeakReference

/** Koin 바깥(expect/actual 기본 생성자 등)에서 애플리케이션 Context가 필요할 때 쓰는 보관소. SleepApp이 채운다. */
object AndroidContextProvider {
    // Context를 직접 들고 있지 않고 WeakReference 객체로 감싸서 보관합니다.
    private var contextRef: WeakReference<Context>? = null

    var context: Context
        get() = contextRef?.get() ?: throw IllegalStateException("Context가 아직 초기화되지 않았습니다.")
        set(value) {
            contextRef = WeakReference(value.applicationContext)
        }
}