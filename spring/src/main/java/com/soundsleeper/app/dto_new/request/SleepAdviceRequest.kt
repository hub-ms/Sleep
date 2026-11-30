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
    /** 사용자 맥락(점수·잔 시간·깬 시각·온보딩 고민). 구버전 앱은 보내지 않는다. */
    val context: SleepAdviceContextDto? = null,
)

/**
 * 조언을 "이 사람의 이번 밤"에 맞추기 위한 맥락. 판정(findings)이 아니므로 근거 코드로 쓰지 않고,
 * 말투·예시·우선순위를 사용자에게 맞추는 데만 쓴다.
 */
data class SleepAdviceContextDto(
    val sleepScore: Int = 0,
    val totalSleepMinutes: Int = 0,
    /** under_6h / 6_7h / 7_8h / over_8h */
    val sleepGoalKey: String? = null,
    /** sleep_latency / frequent_waking / tired_on_waking / noise_sensitive */
    val concerns: List<String> = emptyList(),
    /** faster_sleep_onset / deeper_sleep / refreshed_waking / regular_rhythm */
    val desiredChange: String? = null,
    val wakeEvents: List<WakeEventDto> = emptyList(),
)

/** 잠든 뒤 깬 순간 하나("HH:mm"). */
data class WakeEventDto(
    val time: String = "",
    val durationMinutes: Int = 0,
    val noiseCaused: Boolean = false,
    val noiseDb: Int? = null,
)

/** 앱의 규칙 엔진(SleepAdviceAnalyzer)이 내린 판정 하나. LLM 프롬프트의 입력이 된다. */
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
