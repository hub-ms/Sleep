package com.soundsleeper.app.enum_

import kotlinx.serialization.Serializable

/** 리포트에 보여주는 수면 단계 4가지. */
@Serializable
enum class SleepStageType {
    AWAKE, LIGHT, DEEP, REM,
}