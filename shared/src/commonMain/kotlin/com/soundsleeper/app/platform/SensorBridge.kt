package com.soundsleeper.app.platform

import com.soundsleeper.app.util.StatsUtil
import kotlinx.coroutines.CoroutineScope

expect class SensorBridge() {
    val latestNoiseStats: StatsUtil.RollingStats
    val latestGyroStats: StatsUtil.RollingStats

    // 센서 제어 함수들
    fun startNoiseSensor(scope: CoroutineScope)
    fun stopNoiseSensor()
    fun startGyroscopeSensor(scope: CoroutineScope)
    fun stopGyroscopeSensor()

    // 실험적(Phase 9): 초음파 도플러 호흡 감지. 아직 수면 단계 판정에는 쓰이지 않고
    // 관찰/로그용이다. jvm(데스크톱/테스트)에는 마이크·스피커 구현이 없어 no-op다.
    fun startUltrasonicCarrier(scope: CoroutineScope)
    fun stopUltrasonicCarrier()
    fun consumeLatestBreathRateBpm(): Float?
}