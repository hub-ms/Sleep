package com.soundsleeper.app.platform

/**
 * 뇌파(WAVE) 카테고리 프리셋. 캐리어 톤을 좌우 채널에 [beatHz]만큼 다른 주파수로 내보내
 * 바이노럴 비트를 만든다. 실제 음원 에셋 없이 실시간 합성으로 재생한다.
 */
enum class BrainwavePreset(val carrierHz: Float, val beatHz: Float) {
    DELTA(136f, 2f),
    THETA(136f, 6f),
    ALPHA(136f, 10f),
    BINAURAL(200f, 4f),
    // 💎 프리미엄 뇌파 6종 (2026-11 추가)
    GAMMA(200f, 40f),
    LOW_DELTA(130f, 1f),
    HIGH_THETA(140f, 8f),
    LOW_ALPHA(136f, 8f),
    HIGH_ALPHA(140f, 12f),
    SMR(200f, 14f);

    companion object {
        /** 카탈로그의 음원 이름으로 프리셋을 찾는다. 뇌파 트랙이 아니면 null. */
        fun fromMusicName(musicName: String): BrainwavePreset? = when (musicName) {
            "delta" -> DELTA
            "theta" -> THETA
            "alpha" -> ALPHA
            "binaural" -> BINAURAL
            "gamma" -> GAMMA
            "low_delta" -> LOW_DELTA
            "high_theta" -> HIGH_THETA
            "low_alpha" -> LOW_ALPHA
            "high_alpha" -> HIGH_ALPHA
            "smr" -> SMR
            else -> null
        }
    }
}

/**
 * 자연음/멜로디 트랙(MusicPlayer) 위에 배경으로 겹쳐 재생되는 뇌파 레이어.
 * 두 플레이어가 각자 독립된 오디오 스트림으로 동시에 소리를 내면 OS 오디오 믹서가
 * 자동으로 섞어 주므로, 별도의 PCM 믹싱 로직 없이 레이어링이 성립한다.
 */
interface BrainwaveEngine {
    /** [musicName]에 해당하는 뇌파 프리셋을 [volume]으로 재생한다(이미 재생 중이면 바꾼다). */
    fun play(musicName: String, volume: Float = 0.25f)
    /** 일시 정지한다. */
    fun pause()
    /** 일시 정지한 곳부터 다시 재생한다. */
    fun resume()
    /** 정지하고 오디오 자원을 해제한다. */
    fun stop()

    /**
     * 프리셋 대신 주파수를 직접 지정해 재생한다(프리미엄 맞춤 실시간 뇌파음). 이미 재생 중이면
     * 끊지 않고 새 주파수로 수 초에 걸쳐 부드럽게 옮겨 간다 — 단계가 바뀔 때 소리가 툭 끊기지 않게.
     */
    fun playAdaptive(carrierHz: Float, beatHz: Float, volume: Float = 0.15f) {}
}
