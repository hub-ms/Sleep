package com.somniwave.app.ui.music

import com.somniwave.app.domain.model.SeedMusic
import com.somniwave.app.enum_.MusicCategory
import kotlinx.datetime.LocalDateTime

/** 수면 음악 재생·타이머 화면의 MVI 계약. */
object MusicContract {
    /**
     * 곡을 직접 고르기 전부터 선택돼 있는 기본 곡(무료 자연음). 선택이 비는 상태는 없다.
     * 카탈로그가 로드되면 MusicViewModel 이 같은 이름의 DB 행(즐겨찾기 등 최신 값)으로 바꿔 끼운다.
     * 제목·이미지는 화면이 그리는 시점에 ResourceMapper 로 musicName 에서 읽으므로 여기서는 비워 둔다.
     * musicName 에 "sleep_" 접두사를 붙이지 않는다 — 플레이어가 files/sleep_<musicName>.ogg 로 경로를 만든다.
     */
    val DEFAULT_MUSIC = SeedMusic(
        musicName = "flowing_brook_stream",
        category = MusicCategory.NATURE,
        duration = 1800L,
        volume = 0.5f,
    )

    /** 카탈로그, 선택 곡, 재생 상태, 타이머 설정. */
    data class State(
        val musicList: List<SeedMusic> = emptyList(),
        val selectedMusic: SeedMusic = DEFAULT_MUSIC,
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
        /** 곡을 고른다(null이면 재생을 멈추고 기본 곡으로 돌아간다). 프리미엄 곡을 무료 사용자가 고르면 페이월로 보낸다. */
        data class MusicSelected(val music: SeedMusic?, val isAutoPlay: Boolean = true) : Intent()
        /** 재생/일시 정지를 바꾼다. */
        object TogglePlaying: Intent()

        /** 재생을 멈춘다(타이머 종료·깊은 잠 자동 정지). */
        object StopPlaying: Intent()
        /** 즐겨찾기를 켜고 끈다. */
        data class ToggleFavorite(val music: SeedMusic) : Intent()
        /** 재생 종료 타이머(분)를 정한다. null이면 끈다. */
        data class SetTimer(val minutes: Int?) : Intent()
        /** 깊은 잠에 들면 자동으로 끄는 모드로 바꾼다. */
        object SetAutoStopTimer : Intent()
        /** 측정 중 수면 음악을 함께 틀지 켜고 끈다. */
        data class SetMusicEnabled(val enabled: Boolean) : Intent()
    }

    /** 음악 화면의 일회성 결과. */
    sealed class Effect {
        /** 잠긴 기능을 눌러 페이월로 간다. */
        object NavigateToPaywall : Effect()
    }
}
