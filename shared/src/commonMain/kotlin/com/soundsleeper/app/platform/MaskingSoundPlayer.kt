package com.soundsleeper.app.platform

/**
 * "소음 방어 실드"가 갑작스러운 소음을 가릴 때 잠깐 깔아 주는 마스킹 소리(핑크 노이즈).
 * 수면 음악과는 별개의 스트림이라 음악이 있든 없든 그 위에 겹쳐진다.
 */
interface MaskingSoundPlayer {
    /**
     * [fadeInMillis]에 걸쳐 [volume]까지 키운 뒤 [holdMillis] 동안 유지하고 [fadeOutMillis]에 걸쳐
     * 줄이며 끝낸다. 이미 재생 중이면 유지 시간을 다시 늘린다.
     */
    fun shield(volume: Float, fadeInMillis: Long, holdMillis: Long, fadeOutMillis: Long)

    /** 즉시 멈추고 자원을 해제한다(측정 종료 시). */
    fun stop()
}
