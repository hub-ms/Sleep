package com.soundsleeper.app.domain.insight

import com.soundsleeper.app.domain.premium.PremiumGate
import com.soundsleeper.app.enum_.PredictionStageType
import com.soundsleeper.app.platform.MaskingSoundPlayer
import com.soundsleeper.app.platform.SensorBridge
import com.soundsleeper.app.platform.TrackingManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * 프리미엄 "소음 방어 실드".
 *
 * 측정 중 1초마다 마이크 소음을 [NoiseShieldDetector]에 넣고, 잠든 뒤에 갑자기 튀는 소리가 잡히면
 * 핑크 노이즈를 잠깐(약 1분) 부드럽게 깔아 그 소리를 가린다. 발동 시각은 세션별로 저장해 아침
 * 리포트의 "깨운 원인 타임라인"에서 "막아 낸 소음"으로 보여 준다.
 *
 * 입면 판정: 수면 단계가 AWAKE 가 아니거나, 측정 시작 후 [ONSET_GRACE_MINUTES]분이 지나면 잠든 것으로 본다.
 */
@OptIn(ExperimentalTime::class)
class NoiseShieldController(
    private val sensorBridge: SensorBridge,
    private val trackingManager: TrackingManager,
    private val premiumGate: PremiumGate,
    private val maskingPlayer: MaskingSoundPlayer,
    private val store: NoiseShieldStore,
) {
    private var loopJob: Job? = null

    /** [scope]가 살아 있는 동안 측정 시작/종료를 지켜보며 실드를 켜고 끈다. */
    fun attach(scope: CoroutineScope) {
        scope.launch {
            trackingManager.trackingState
                .map { it.isTracking to it.sessionId }
                .distinctUntilChanged()
                .collect { (isTracking, sessionId) ->
                    loopJob?.cancel()
                    loopJob = null
                    maskingPlayer.stop()
                    if (isTracking && sessionId != null) {
                        loopJob = scope.launch { runLoop(sessionId) }
                    }
                }
        }
    }

    private suspend fun runLoop(sessionId: String) {
        val detector = NoiseShieldDetector()
        while (currentCoroutineContext().isActive) {
            delay(SAMPLE_INTERVAL_MILLIS)
            if (!premiumGate.isPremium.value || !store.isEnabled) continue
            val state = trackingManager.trackingState.value
            if (!state.isTracking) break
            val isAsleep = state.currentSleepStageType != PredictionStageType.AWAKE ||
                state.elapsedMillis >= ONSET_GRACE_MINUTES * 60_000L
            val now = Clock.System.now().toEpochMilliseconds()
            if (detector.feed(sensorBridge.latestNoiseStats.last, now, isAsleep)) {
                maskingPlayer.shield(
                    volume = MASKING_VOLUME,
                    fadeInMillis = FADE_IN_MILLIS,
                    holdMillis = HOLD_MILLIS,
                    fadeOutMillis = FADE_OUT_MILLIS,
                )
                store.record(sessionId, now)
            }
        }
    }

    private companion object {
        const val SAMPLE_INTERVAL_MILLIS = 1_000L
        const val ONSET_GRACE_MINUTES = 30L
        const val MASKING_VOLUME = 0.18f
        // 소리가 갑자기 커지면 그 자체가 각성 자극이 된다 — 빠르지만 부드럽게 올린다.
        const val FADE_IN_MILLIS = 1_500L
        const val HOLD_MILLIS = 45_000L
        const val FADE_OUT_MILLIS = 15_000L
    }
}
