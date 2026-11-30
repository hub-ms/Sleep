package com.soundsleeper.app.enum_

/** 모델이 30초마다 내는 수면 단계(AASM 기준 5단계). 리포트에서는 N1·N2를 LIGHT로, N3를 DEEP으로 묶는다. */
enum class PredictionStageType {
    AWAKE, N1, N2, N3, REM
}