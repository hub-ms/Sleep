package com.soundsleeper.app.util

import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.enum_.AuthProvider
import kotlin.time.Clock

/** 수면 세션 ID 생성기. */
object IdGenerator {
    /** "session_<로그인수단>_<사용자ID 끝 8자>_<epoch ms>_<랜덤 6자리 16진수>" 형식의 세션 ID. 여러 기기에서 만들어도 겹치지 않는다. */
    fun generateSessionId(user: User.AuthInfo): String {
        val prefix = when (user) {
            is User.AuthInfo.Guest -> "guest"
            is User.AuthInfo.Member -> when (user.provider) {
                AuthProvider.KAKAO -> "kakao"
                AuthProvider.GOOGLE -> "google"
            }
        }
        val shortId = when (user) {
            User.AuthInfo.Guest -> "guest"
            is User.AuthInfo.Member -> user.authId.takeLast(8)
        }
        val timestamp = Clock.System.now().toEpochMilliseconds()
        val random = (0..0xFFFFFF)
            .random()
            .toString(16)
            .padStart(6, '0')
        return "session_${prefix}_${shortId}_${timestamp}_$random"
    }
}
