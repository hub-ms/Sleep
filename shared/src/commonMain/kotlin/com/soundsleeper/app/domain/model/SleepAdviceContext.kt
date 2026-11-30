package com.soundsleeper.app.domain.model

/**
 * AI 조언을 "이 사람의 이번 밤"에 맞추기 위한 맥락. 판정(findings)만으로는 누구에게나 같은
 * 일반론이 나오기 쉬워, 점수·실제 잔 시간·깬 시각과 원인·온보딩에서 말한 고민을 함께 보낸다.
 * 원본 센서 데이터나 개인 식별 정보는 담지 않는다.
 *
 * @property sleepGoalKey 온보딩 목표 수면 시간 보기 key(under_6h, 6_7h, 7_8h, over_8h).
 * @property concerns 온보딩 고민 보기 key(sleep_latency, frequent_waking, tired_on_waking, noise_sensitive).
 * @property desiredChange 온보딩 바라는 변화 보기 key(faster_sleep_onset, deeper_sleep, refreshed_waking, regular_rhythm).
 */
data class SleepAdviceContext(
    val sleepScore: Int,
    val totalSleepMinutes: Int,
    val sleepGoalKey: String? = null,
    val concerns: List<String> = emptyList(),
    val desiredChange: String? = null,
    val wakeEvents: List<WakeEvent> = emptyList(),
) {
    /** 잠든 뒤 깬 순간 하나. [time] 은 "HH:mm". */
    data class WakeEvent(
        val time: String,
        val durationMinutes: Int,
        val noiseCaused: Boolean,
        val noiseDb: Int? = null,
    )

    /** 캐시 키에 넣을 짧은 지문. 같은 세션이라도 맥락이 바뀌면(설문 수정 등) 다시 받는다. */
    fun fingerprint(): String = hashCode().toUInt().toString(16)
}
