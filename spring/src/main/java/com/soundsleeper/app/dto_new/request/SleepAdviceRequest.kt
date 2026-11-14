package com.soundsleeper.app.dto_new.request

/**
 * 앱이 보내는 것은 원본 센서 데이터가 아니라 이미 판정이 끝난 결과다.
 * 서버는 이 판정을 해석하지 않고 문장으로만 옮긴다.
 */
data class SleepAdviceRequest(
    val sessionId: String = "",
    val findings: List<SleepFindingDto> = emptyList(),
    /** "MONDAY".."SUNDAY". LLM이 요일 맥락을 자연스럽게 짚을 수 있게 하는 용도일 뿐, 판정에는 쓰지 않는다. */
    val dayOfWeek: String = "",
)

data class SleepFindingDto(
    val code: String = "",
    val severity: String = "",
    val measured: Double = 0.0,
    val threshold: Double = 0.0,
    /** 개인 최근 평균(있을 때만) — 전역 기준이 아니라 본인 과거 기록과 비교하는 판정에 쓴다. */
    val baselineValue: Double? = null,
    /** 위 평균에 실제로 들어간 측정 일수. */
    val baselineSampleCount: Int? = null,
)
