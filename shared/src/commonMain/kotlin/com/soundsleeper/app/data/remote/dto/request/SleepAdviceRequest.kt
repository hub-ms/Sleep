package com.soundsleeper.app.data.remote.dto.request

import kotlinx.serialization.Serializable

@Serializable
data class SleepAdviceRequest(
    val sessionId: String,
    val findings: List<SleepFindingDto>,
    /** "MONDAY".."SUNDAY". LLM이 요일 맥락을 자연스럽게 짚을 수 있게 하는 용도일 뿐, 판정에는 쓰지 않는다. */
    val dayOfWeek: String = "",
)

@Serializable
data class SleepFindingDto(
    /** SleepAdviceAnalyzer.FindingCode 이름. */
    val code: String,
    /** INFO / WARNING / CRITICAL */
    val severity: String,
    val measured: Double,
    val threshold: Double,
    /** 개인 최근 평균(있을 때만) — SleepAdviceAnalyzer.Finding.baselineValue 그대로. */
    val baselineValue: Double? = null,
    val baselineSampleCount: Int? = null,
)
