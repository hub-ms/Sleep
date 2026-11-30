package com.soundsleeper.app.platform

import com.soundsleeper.app.domain.model.SleepMusic
import kotlinx.coroutines.flow.StateFlow

/** 재생할 소리의 종류. 애셋 파일 이름 앞에 붙는 접두사(예: "sleep_" + 이름 + ".ogg")를 정한다. */
enum class SoundType(val prefix: String) {
    ALARM("alarm_"),
    SLEEP("sleep_")
}

/** 수면 음악·알람 소리 재생기(반복 재생). */
interface MusicPlayer {
    val isPlaying: Boolean

    /**
     * 수면 음악(SoundType.SLEEP)이 **실제로** 소리를 내고 있는지. 화면의 재생 표시가 플레이어
     * 상태와 어긋나지 않게(재생 중으로 보이는데 소리가 안 나는 문제) 되돌려 받는 용도다.
     * 구현이 추적하지 않으면 null.
     */
    val sleepMusicPlayingFlow: StateFlow<Boolean>? get() = null
    /** [musicName] 소리를 [startSeconds]초 지점부터 [volume]으로 반복 재생한다. */
    suspend fun play(musicName: String, type: SoundType, startSeconds: Int = 0, volume: Float = 0.4f)
    /** 일시 정지한다(위치는 기억한다). */
    suspend fun pause()
    /** 일시 정지한 위치부터 다시 재생한다. */
    suspend fun resume()
    /** [seconds]초 지점으로 옮긴다. */
    suspend fun seek(seconds: Int)
    /** 정지하고 플레이어를 해제한다. */
    fun stop()
    /** 재생 음량(0~1)을 바꾼다(페이드아웃에도 쓴다). */
    fun setVolume(volume: Float)
    /** 카탈로그에서 곡을 찾아 재생 준비를 한다. 없는 이름이면 null. */
    suspend fun loadMusic(musicName: String?): SleepMusic?
}
