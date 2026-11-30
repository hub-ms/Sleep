package com.soundsleeper.app.data.remote.dto.request

import kotlinx.serialization.Serializable

/** LLM 조언 요청(세션 ID, 판정 목록, 요일). */
@Serializable
data class SleepAdviceRequest(
    val sessionId: String,
    val findings: List<SleepFindingDto>,
    /** "MONDAY".."SUNDAY". LLM이 요일 맥락을 자연스럽게 짚을 수 있게 하는 용도일 뿐, 판정에는 쓰지 않는다. */
    val dayOfWeek: String = "",
    /** 사용자 맥락(점수·잔 시간·깬 시각·온보딩 고민). 없으면 판정만으로 조언한다(구버전 호환). */
    val context: SleepAdviceContextDto? = null,
)

/** [com.soundsleeper.app.domain.model.SleepAdviceContext] 를 서버로 보내는 형태. */
@Serializable
data class SleepAdviceContextDto(
    val sleepScore: Int,
    val totalSleepMinutes: Int,
    val sleepGoalKey: String? = null,
    val concerns: List<String> = emptyList(),
    val desiredChange: String? = null,
    val wakeEvents: List<WakeEventDto> = emptyList(),
)

/** 깬 순간 하나("HH:mm", 분, 소음 원인 여부, dB). */
@Serializable
data class WakeEventDto(
    val time: String,
    val durationMinutes: Int,
    val noiseCaused: Boolean,
    val noiseDb: Int? = null,
)

/** 판정 하나를 서버로 보내는 형태. */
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
