package com.soundsleeper.app.ui.music

import com.soundsleeper.app.domain.model.SleepMusic
import kotlinx.datetime.LocalDateTime

object MusicContract {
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
        val sleepTimerMinutes: Int = 30,
        val fadeOutSeconds: Int = 0,
        val isAutoRecommendEnabled: Boolean = false,
        // 뇌파(WAVE) 프리셋은 자연음/멜로디 트랙과 별개로 배경에 겹쳐 재생되는 레이어다.
        // selectedMusic과 독립된 슬롯으로 둬서 메인 트랙 선택/정지 로직을 건드리지 않는다.
        val selectedWaveMusic: SleepMusic? = null,
    )
    sealed class Intent {
        data class MusicSelected(val music: SleepMusic?, val isAutoPlay: Boolean = true) : Intent()
        object TogglePlaying: Intent()

        object StopPlaying: Intent()
        object ToggleAlarmPreview : Intent()
        data class ToggleFavorite(val music: SleepMusic) : Intent()
        data class SetTimer(val minutes: Int?) : Intent()
        object SetAutoStopTimer : Intent()
        data class ChangeFadeOut(val seconds: Int) : Intent()
        data class SetAutoRecommend(val enabled: Boolean) : Intent()
        /** WAVE 카테고리 카드를 탭했을 때. 같은 트랙이면 끄고, 다르면 바꿔 켠다. */
        data class WaveOverlayToggled(val music: SleepMusic) : Intent()
    }

    sealed class Effect {
        object NavigateToPaywall : Effect()
    }
}


