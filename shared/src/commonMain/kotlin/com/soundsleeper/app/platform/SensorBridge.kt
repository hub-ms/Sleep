package com.soundsleeper.app.platform

import com.soundsleeper.app.util.StatsUtil
import kotlinx.coroutines.CoroutineScope

/** 측정 중 마이크(소음 dB)를 읽어 최근 통계를 제공하는 창구. */
expect class SensorBridge() {
    val latestNoiseStats: StatsUtil.RollingStats

    // 센서 제어 함수들
    fun startNoiseSensor(scope: CoroutineScope)
    /** 마이크 녹음을 멈추고 자원을 해제한다. */
    fun stopNoiseSensor()

    // 초음파 도플러 호흡 감지. 스피커로 반송파를 틀고 마이크로 흉곽 움직임을 읽어 호흡 피처 6열을
    // 만든다(수면 단계 모델의 breath_input). jvm(데스크톱/테스트)에는 마이크·스피커가 없어 no-op다.
    fun startUltrasonicCarrier(scope: CoroutineScope)
    /** 초음파 반송파 재생을 멈춘다. */
    fun stopUltrasonicCarrier()
    /**
     * 가장 최근 30초 에포크에서 계산한 호흡 피처 6열을 꺼내고 비운다. 아직 없으면 null.
     * 열 순서는 [com.soundsleeper.app.util.BreathFeatureExtractor] 를 따른다.
     */
    fun consumeLatestBreathFeatures(): FloatArray?
}