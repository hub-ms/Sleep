package com.soundsleeper.app.ui.music

import com.soundsleeper.app.domain.model.SleepMusic
import kotlinx.datetime.LocalDateTime

/** 수면 음악 재생·타이머 화면의 MVI 계약. */
object MusicContract {
    /** 카탈로그, 선택 곡, 재생 상태, 타이머 설정. */
    data class State(
        val musicList: List<SleepMusic> = emptyList(),
        val selectedMusic: SleepMusic? = null,
        val isPlaying: Boolean = false,
        val isFavorite: Boolean = false,
        val startTime: LocalDateTime? = null,
        val elapsedSeconds: Int = 0,
        val timerMinutes: Int? = 30,
        val remainingSeconds: Int? = null,
        val isAutoStopEnabled: Boolean = true,
        /** 측정할 때 수면 음악을 함께 틀지(홈 토글). 끄면 음악 없이 측정한다. */
        val isMusicEnabled: Boolean = true,
    )
    /** 음악 화면의 사용자 동작. */
    sealed class Intent {
        /** 곡을 고른다(null이면 선택 해제). 프리미엄 곡을 무료 사용자가 고르면 페이월로 보낸다. */
        data class MusicSelected(val music: SleepMusic?, val isAutoPlay: Boolean = true) : Intent()
        /** 재생/일시 정지를 바꾼다. */
        object TogglePlaying: Intent()

        /** 재생을 멈춘다(타이머 종료·깊은 잠 자동 정지). */
        object StopPlaying: Intent()
        /** 즐겨찾기를 켜고 끈다. */
        data class ToggleFavorite(val music: SleepMusic) : Intent()
        /** 재생 종료 타이머(분)를 정한다. null이면 끈다. */
        data class SetTimer(val minutes: Int?) : Intent()
        /** 깊은 잠에 들면 자동으로 끄는 모드로 바꾼다. */
        object SetAutoStopTimer : Intent()
        /** 측정 중 수면 음악을 함께 틀지 켜고 끈다. */
        data class SetMusicEnabled(val enabled: Boolean) : Intent()
        /** 음악 탭에 들어왔는데 고른 곡이 없으면 [music]을 재생하지 않고 선택만 해 둔다. */
        data class SelectDefaultIfNone(val music: SleepMusic) : Intent()
    }

    /** 음악 화면의 일회성 결과. */
    sealed class Effect {
        /** 잠긴 기능을 눌러 페이월로 간다. */
        object NavigateToPaywall : Effect()
    }
}
