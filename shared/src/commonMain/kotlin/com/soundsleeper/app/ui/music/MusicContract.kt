package com.soundsleeper.app.ui.music

import com.soundsleeper.app.domain.brainwave.AdaptiveBrainwaveSelector
import com.soundsleeper.app.domain.model.SleepMusic
import kotlinx.datetime.LocalDateTime

/** 수면 음악 재생·타이머 화면의 MVI 계약. */
object MusicContract {
    /** 카탈로그, 선택 곡, 재생 상태, 타이머·페이드아웃·자동 추천 설정. */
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
        val fadeOutSeconds: Int = 0,
        // 뇌파(WAVE) 프리셋은 자연음/멜로디 트랙과 별개로 배경에 겹쳐 재생되는 레이어다.
        // selectedMusic과 독립된 슬롯으로 둬서 메인 트랙 선택/정지 로직을 건드리지 않는다.
        val selectedWaveMusic: SleepMusic? = null,
        // 프리미엄 "맞춤 실시간 뇌파음": 측정 중 수면 단계에 맞춰 바이노럴 비트를 함께 들려줄지(설정).
        val isAdaptiveBrainwaveEnabled: Boolean = true,
        /** 출시 범위 스위치. false면 맞춤 뇌파 칩을 숨기고 자동 재생도 하지 않는다. */
        val isAdaptiveBrainwaveAvailable: Boolean = true,
        // 지금 실제로 합성 중인 대역. 측정 중이 아니거나 꺼져 있으면 null.
        val adaptiveBrainwaveBand: AdaptiveBrainwaveSelector.Band? = null,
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
        /** 종료 전 페이드아웃 길이(초)를 정한다(프리미엄). */
        data class ChangeFadeOut(val seconds: Int) : Intent()
        /** 측정 중 맞춤 실시간 뇌파음을 켜고 끈다(프리미엄 — 무료 사용자는 페이월로). */
        object ToggleAdaptiveBrainwave : Intent()
        /** 무료 사용자가 프리미엄 전용 설정(페이드아웃 등)을 눌렀다 — 페이월로 보낸다. */
        object PremiumSettingClicked : Intent()
        /** WAVE 카테고리 카드를 탭했을 때. 같은 트랙이면 끄고, 다르면 바꿔 켠다. */
        data class WaveOverlayToggled(val music: SleepMusic) : Intent()
    }

    /** 음악 화면의 일회성 결과. */
    sealed class Effect {
        /** 잠긴 기능을 눌러 페이월로 간다. */
        object NavigateToPaywall : Effect()
        /** 뇌파(WAVE) 트랙을 처음 켤 때 한 번만: 헤드폰이 있어야 효과가 있다는 안내. */
        object ShowWaveHeadphoneNotice : Effect()
    }
}


