package com.soundsleeper.app.domain.brainwave

import com.soundsleeper.app.enum_.PredictionStageType

/**
 * 프리미엄 "맞춤 실시간 뇌파음": 측정 중 실시간으로 판정되는 수면 단계와 경과 시간, 사용자 성향에 맞춰
 * 수면 음악 위에 겹칠 바이노럴 비트의 목표 주파수를 고른다(화면·오디오와 분리한 순수 로직).
 *
 * 흐름: 잠들기 전 알파(10Hz)에서 시작해 입면 구간 동안 세타(6Hz)로 천천히 내려가고,
 * 얕은 잠에서는 세타, 깊은 잠에서는 델타, 렘에서는 세타를 유지한다. 깸이 감지되면 다시 세타로
 * 받쳐 준다. 의학적 효능을 단정하는 기능이 아니라 "잠드는 흐름에 맞춰 소리가 함께 낮아지는"
 * 경험을 주는 큐레이션이다.
 */
object AdaptiveBrainwaveSelector {

    /** 사용자 성향(온보딩 설문에서 읽는다). */
    data class Profile(
        /** 잠들기 어려움을 고민으로 골랐다 → 입면 유도 구간을 길게 둔다. */
        val hasSleepOnsetConcern: Boolean = false,
        /** 깊은 잠·개운한 기상을 바란다 → 깊은 잠 구간을 더 낮은 델타로. */
        val wantsDeeperSleep: Boolean = false,
    )

    /** 뇌파 대역 이름(화면 표시용). */
    enum class Band { ALPHA, THETA, DELTA }

    data class Target(val carrierHz: Float, val beatHz: Float, val band: Band)

    const val CARRIER_HZ = 136f
    const val ALPHA_HZ = 10f
    const val THETA_HZ = 6f
    const val LIGHT_THETA_HZ = 5f
    const val DELTA_HZ = 2f
    const val DEEP_DELTA_HZ = 1.5f
    const val DEFAULT_ONSET_MINUTES = 20
    const val LONG_ONSET_MINUTES = 35

    fun select(stage: PredictionStageType?, elapsedMinutes: Long, profile: Profile = Profile()): Target {
        val onsetMinutes = if (profile.hasSleepOnsetConcern) LONG_ONSET_MINUTES else DEFAULT_ONSET_MINUTES
        return when (stage) {
            null, PredictionStageType.AWAKE -> {
                if (elapsedMinutes < onsetMinutes) {
                    // 입면 구간: 알파에서 세타로 선형으로 내려간다.
                    val t = (elapsedMinutes.toFloat() / onsetMinutes).coerceIn(0f, 1f)
                    val beat = ALPHA_HZ + (THETA_HZ - ALPHA_HZ) * t
                    Target(CARRIER_HZ, beat, if (beat > 8f) Band.ALPHA else Band.THETA)
                } else {
                    // 입면 구간이 지났는데 깨어 있거나 밤중에 깼다 → 세타로 다시 잠을 받친다.
                    Target(CARRIER_HZ, THETA_HZ, Band.THETA)
                }
            }
            PredictionStageType.N1, PredictionStageType.N2 -> Target(CARRIER_HZ, LIGHT_THETA_HZ, Band.THETA)
            PredictionStageType.N3 -> Target(
                CARRIER_HZ,
                if (profile.wantsDeeperSleep) DEEP_DELTA_HZ else DELTA_HZ,
                Band.DELTA,
            )
            PredictionStageType.REM -> Target(CARRIER_HZ, THETA_HZ, Band.THETA)
        }
    }

    /** 설문 답(보기 key)으로 성향을 만든다. */
    fun profileFromSurvey(answerKeys: Collection<String>): Profile = Profile(
        hasSleepOnsetConcern = "sleep_latency" in answerKeys || "faster_sleep_onset" in answerKeys,
        wantsDeeperSleep = "deeper_sleep" in answerKeys || "tired_on_waking" in answerKeys,
    )
}
