package com.soundsleeper.app.platform

import com.soundsleeper.app.util.StatsUtil
import kotlinx.coroutines.CoroutineScope

/** JVM에는 마이크가 없다. 통계는 기본값(0)이고 시작·정지는 아무것도 하지 않는다. */
actual class SensorBridge {
    actual val latestNoiseStats: StatsUtil.RollingStats get() = StatsUtil.RollingStats()

    /** 아무것도 하지 않는다. */
    actual fun startNoiseSensor(scope: CoroutineScope) {}
    /** 아무것도 하지 않는다. */
    actual fun stopNoiseSensor() {}
    /** 아무것도 하지 않는다. */
    actual fun startUltrasonicCarrier(scope: CoroutineScope) {}
    /** 아무것도 하지 않는다. */
    actual fun stopUltrasonicCarrier() {}
    /** 항상 null. */
    actual fun consumeLatestBreathFeatures(): FloatArray? = null
}
