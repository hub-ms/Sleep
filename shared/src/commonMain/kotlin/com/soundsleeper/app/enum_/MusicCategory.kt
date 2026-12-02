package com.soundsleeper.app.enum_

import com.soundsleeper.app.ComponentResource
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.ic_bookmark_filled
import com.soundsleeper.app.resources.music_category_ambient
import com.soundsleeper.app.resources.music_category_daily
import com.soundsleeper.app.resources.music_category_nature
import com.soundsleeper.app.resources.music_category_wave

/** 수면 음악 카테고리와 화면 라벨 리소스. */
enum class MusicCategory(override val resId: Any) : ComponentResource {
    FAVORITE(Res.drawable.ic_bookmark_filled),
    NATURE(Res.string.music_category_nature),
    /** 기차·카페·시계·고양이처럼 생활 공간의 소리. */
    DAILY(Res.string.music_category_daily),
    AMBIENT(Res.string.music_category_ambient),
    /** 예전 빌드의 뇌파 프리셋. 기능은 제거됐지만 기존 설치 DB 에 남은 행을 읽을 수 있게 값만 남겨 둔다(화면에서는 숨김). */
    WAVE(Res.string.music_category_wave),
}
