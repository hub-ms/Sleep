package com.soundsleeper.app.dto_new.response

/** 수면 조언 응답. [source]는 "LLM"(새로 생성) 또는 "CACHE"(캐시 적중). */
data class SleepAdviceResponse(
    val sessionId: String,
    val adviceText: String,
    /** "LLM" 또는 "CACHE". 비용 추적용. */
    val source: String,
)
