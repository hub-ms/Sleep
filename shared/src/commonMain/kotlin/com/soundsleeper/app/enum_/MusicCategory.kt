package com.soundsleeper.app.enum_

import com.soundsleeper.app.ComponentResource
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.ic_bookmark_filled
import com.soundsleeper.app.resources.music_category_ambient
import com.soundsleeper.app.resources.music_category_nature
import com.soundsleeper.app.resources.music_category_wave

/** 수면 음악 카테고리와 화면 라벨 리소스. */
enum class MusicCategory(override val resId: Any) : ComponentResource {
    FAVORITE(Res.drawable.ic_bookmark_filled),
    NATURE(Res.string.music_category_nature),
    AMBIENT(Res.string.music_category_ambient),
    /** 바이노럴 뇌파 — 음원 없이 실시간 합성(BrainwaveEngine), 메인 트랙 위에 겹쳐 재생. */
    WAVE(Res.string.music_category_wave),
}
