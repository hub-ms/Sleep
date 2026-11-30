package com.soundsleeper.app.util

/** 가입 시 서버(AuthService)가 붙여 주는 기본 닉네임 생성기("SleepyMoon123" 형식). */
object NicknameGenerator {

    private val adjectives = listOf("Sleepy", "Dreamy", "Calm", "Silent", "Night")
    private val nouns = listOf("Moon", "Star", "Cloud", "Owl", "Dream")

    /** 형용사 + 명사 + 세 자리 숫자를 무작위로 조합한다. */
    fun generate(): String {
        return "${adjectives.random()}${nouns.random()}${(100..999).random()}"
    }
}