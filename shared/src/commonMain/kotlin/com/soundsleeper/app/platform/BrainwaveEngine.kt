package com.soundsleeper.app.platform

/**
 * 뇌파(WAVE) 카테고리 프리셋. 캐리어 톤을 좌우 채널에 [beatHz]만큼 다른 주파수로 내보내
 * 바이노럴 비트를 만든다. 실제 음원 에셋 없이 실시간 합성으로 재생한다.
 */
enum class BrainwavePreset(val carrierHz: Float, val beatHz: Float) {
    DELTA(136f, 2f),
    THETA(136f, 6f),
    ALPHA(136f, 10f),
    BINAURAL(200f, 4f);

    companion object {
        fun fromMusicName(musicName: String): BrainwavePreset? = when (musicName) {
            "delta" -> DELTA
            "theta" -> THETA
            "alpha" -> ALPHA
            "binaural" -> BINAURAL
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
    fun play(musicName: String, volume: Float = 0.25f)
    fun pause()
    fun resume()
    fun stop()
}
