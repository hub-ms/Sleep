package com.soundsleeper.app.util

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 초음파 연속파(CW) 도플러 기반 비접촉 호흡 감지 — 복조 알고리즘.
 *
 * `ml/script/ultrasonic_breath_sensing.py`의 `quadrature_demod`/`extract_breath_phase`와
 * **같은 수학**을 실시간 스트리밍(한 샘플씩 들어오는 구조)에 맞게 포팅한 것이다. 파이썬
 * 쪽은 합성 신호(진짜 15회/분)로 복조 결과가 오차 0으로 일치함을 이미 검증했다 — 이
 * 포팅이 맞는지는 [UltrasonicDemodulatorTest]가 같은 방식으로 다시 검증한다.
 *
 * 원리: 스피커로 캐리어(순음, 기본 18kHz)를 계속 틀고 마이크로 동시에 녹음한다. 가슴이
 * 움직이면(호흡) 반사파의 위상이 미세하게 변하는데, 캐리어를 0Hz로 내린 뒤(직교 복조)
 * 그 복소 신호의 위상 변화를 풀어서(unwrap) 호흡대역(0.1~0.6Hz)만 걸러내면 호흡 파형이
 * 나온다.
 *
 * ⚠️ 파이썬 쪽은 `scipy.signal.sosfiltfilt`(양방향, 위상 왜곡 없음, 4차)를 쓰지만 이건
 * 전체 녹음을 다 가진 뒤에만 가능한 오프라인 처리다. 여기는 샘플이 들어오는 대로 바로
 * 처리해야 하는 실시간 스트리밍이라 **인과적(causal) 바이쿼드 2단 직렬**(=4차 상당)로
 * 대신한다 — 위상이 약간 지연되지만(호흡 리듬을 보는 데는 무관) 크기 응답은 비슷하다.
 *
 * ⚠️ **실기기 테스트로 드러난 수치 버그 두 가지(둘 다 고쳐짐)**:
 *  1. 믹싱 기준 위상을 "계속 커지는 샘플 카운터 × 2π·fc/fs"로 매번 다시 계산했더니,
 *     카운터가 수백만을 넘어가면서(수십 초만 지나도) `sin/cos` 인자의 소수부 정밀도가
 *     깨져 위상이 서서히 틀어졌다 — 로그에서 실행 시간이 길어질수록 진폭이 더 날뛰는
 *     패턴과 일치한다. **매 샘플 2π 안으로 접어 넣는 위상 누산기(NCO)**로 바꿨다.
 *  2. 호흡대역 필터(0.1~0.6Hz)를 48kHz 샘플레이트에서 그대로 돌렸더니 컷오프/샘플레이트
 *     비가 480,000:1 수준이라 바이쿼드 계수가 수치적으로 ill-conditioned 해져
 *     진폭이 1e-131~0.1(100자리 이상)까지 튀었다. 베이스밴드 위상을 **먼저 다운샘플링한
 *     뒤** 그 낮은 유효 샘플레이트에서 호흡대역 필터를 돌리도록 고쳤다(비율이
 *     0.1/100=0.001 수준으로 좋아진다 — `scipy` 의 SOS 가 이 문제를 안 겪은 이유와 같다).
 */
class UltrasonicDemodulator(
    private val sampleRateHz: Int,
    private val carrierHz: Double,
    /** 캐리어를 0Hz로 내린 뒤 I/Q 를 거르는 저역통과 차단주파수. 도플러 편이는 이 안에 다 들어간다. */
    basebandCutoffHz: Double = 50.0,
    /** 호흡대역 하한(Hz). 6회/분. */
    private val breathLoHz: Double = 0.1,
    /** 호흡대역 상한(Hz). 36회/분. */
    private val breathHiHz: Double = 0.6,
    /**
     * 호흡대역 필터를 돌리기 전 다운샘플링 비율. 48000Hz 기준 기본 480배 → 유효 100Hz.
     * 호흡은 최고 0.6Hz(36회/분)라 나이퀴스트(50Hz)에 비하면 한참 여유 있다.
     */
    private val breathDecimationFactor: Int = 480,
) {
    // 믹싱 기준 위상 누산기(NCO). 샘플마다 고정 증분을 더하고 ±π 밖으로 나가면 2π를
    // 빼거나 더해 항상 작은 범위 안에 묶어 둔다 — sin/cos 인자가 절대 커지지 않는다.
    private var mixPhase = 0.0
    private val mixPhaseIncrement = -2.0 * PI * carrierHz / sampleRateHz

    private val lpI1 = Biquad.lowpass(sampleRateHz.toDouble(), basebandCutoffHz)
    private val lpI2 = Biquad.lowpass(sampleRateHz.toDouble(), basebandCutoffHz)
    private val lpQ1 = Biquad.lowpass(sampleRateHz.toDouble(), basebandCutoffHz)
    private val lpQ2 = Biquad.lowpass(sampleRateHz.toDouble(), basebandCutoffHz)

    // 위상 unwrap 상태 — 연속된 두 샘플의 위상 도약을 보고 2π 배수를 누적한다.
    private var prevPhase = 0.0
    private var unwrapOffset = 0.0
    private var hasPrevPhase = false

    private val breathSampleRateHz = sampleRateHz.toDouble() / breathDecimationFactor
    private val breathHp1 = Biquad.highpass(breathSampleRateHz, breathLoHz)
    private val breathHp2 = Biquad.highpass(breathSampleRateHz, breathLoHz)
    private val breathLp1 = Biquad.lowpass(breathSampleRateHz, breathHiHz)
    private val breathLp2 = Biquad.lowpass(breathSampleRateHz, breathHiHz)
    private var decimationCounter = 0
    private var lastBreathOutput = 0.0

    /** 캐리어가 실제로 얼마나 강하게 들어오는지(진단용). I/Q 저역통과 뒤 복소 진폭. */
    var lastCarrierAmplitude: Double = 0.0
        private set

    /**
     * 대역통과 **전**의 펼친(unwrapped) 위상 — 흉곽 변위에 비례하는 원 호흡 파형이다. 호흡 피처
     * 계산([BreathFeatureExtractor])은 이 값을 8Hz 로 내려 쓴다. 이미 걸러진 [processSample] 반환값을
     * 쓰면 품질 열(호흡 대역 전력 / 전체 변동 전력)이 늘 1 에 가까워져 학습 분포와 달라진다.
     */
    var lastUnwrappedPhase: Double = 0.0
        private set

    /**
     * 샘플 하나(−1..1 정규화된 PCM)를 처리해 그 시점의 **호흡대역 위상 신호**를 돌려준다.
     * 이 반환값을 길게 이어 붙이면 `ml/script` 쪽 ②번 그래프(복조된 호흡 파형)와 같은 것이다.
     * 다운샘플링 경계가 아닌 샘플에서는 직전 호흡대역 출력값을 그대로 돌려준다(계단식) —
     * 호흡(0.1~0.6Hz)에 비하면 [breathDecimationFactor] 간격도 훨씬 촘촘해 무해하다.
     */
    fun processSample(x: Double): Double {
        // 직교 복조: 캐리어를 0Hz로 내린다.
        val mixedI = x * cos(mixPhase)
        val mixedQ = x * sin(mixPhase)
        mixPhase += mixPhaseIncrement
        if (mixPhase > PI) mixPhase -= 2.0 * PI
        else if (mixPhase < -PI) mixPhase += 2.0 * PI

        // 저역통과(2단 직렬) — 캐리어 주변의 아주 작은 도플러 편이만 남긴다.
        val i = lpI2.process(lpI1.process(mixedI))
        val q = lpQ2.process(lpQ1.process(mixedQ))
        lastCarrierAmplitude = sqrt(i * i + q * q)

        val phase = atan2(q, i)
        if (!hasPrevPhase) {
            prevPhase = phase
            hasPrevPhase = true
        }
        val delta = phase - prevPhase
        when {
            delta > PI -> unwrapOffset -= 2.0 * PI
            delta < -PI -> unwrapOffset += 2.0 * PI
        }
        prevPhase = phase
        val unwrapped = phase + unwrapOffset
        lastUnwrappedPhase = unwrapped

        decimationCounter++
        if (decimationCounter >= breathDecimationFactor) {
            decimationCounter = 0
            // 호흡대역 대역통과 = 고역통과(느린 드리프트 제거) → 저역통과(빠른 잡음 제거).
            val hp = breathHp2.process(breathHp1.process(unwrapped))
            lastBreathOutput = breathLp2.process(breathLp1.process(hp))
        }
        return lastBreathOutput
    }

    /** 세션을 새로 시작할 때 모든 필터/unwrap/위상 상태를 초기화한다. */
    fun reset() {
        mixPhase = 0.0
        hasPrevPhase = false
        prevPhase = 0.0
        unwrapOffset = 0.0
        lastCarrierAmplitude = 0.0
        lastUnwrappedPhase = 0.0
        decimationCounter = 0
        lastBreathOutput = 0.0
        for (f in listOf(lpI1, lpI2, lpQ1, lpQ2, breathHp1, breathHp2, breathLp1, breathLp2)) f.reset()
    }
}

/**
 * 표준 RBJ Audio EQ Cookbook 2차 바이쿼드(direct form I). 저역/고역통과만 쓴다.
 * Q = 1/sqrt(2) (버터워스, 최대로 평탄한 통과대역) 고정.
 */
class Biquad private constructor(
    private val b0: Double, private val b1: Double, private val b2: Double,
    private val a1: Double, private val a2: Double,
) {
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    /** 표본 하나를 필터에 통과시킨 출력. */
    fun process(x: Double): Double {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x
        y2 = y1; y1 = y
        return y
    }

    /** 필터 내부 상태(지난 입력·출력)를 비운다. */
    fun reset() {
        x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0
    }

    companion object {
        private const val Q = 0.7071067811865476 // 1/sqrt(2)

        /** Q=1/√2(Butterworth) 2차 저역 통과 필터 계수(RBJ 오디오 EQ 쿡북 식). */
        fun lowpass(sampleRateHz: Double, cutoffHz: Double): Biquad {
            val w0 = 2.0 * PI * cutoffHz / sampleRateHz
            val cosw0 = cos(w0)
            val alpha = sin(w0) / (2.0 * Q)
            val b0 = (1.0 - cosw0) / 2.0
            val b1 = 1.0 - cosw0
            val b2 = (1.0 - cosw0) / 2.0
            val a0 = 1.0 + alpha
            val a1 = -2.0 * cosw0
            val a2 = 1.0 - alpha
            return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        }

        /** Q=1/√2(Butterworth) 2차 고역 통과 필터 계수(RBJ 오디오 EQ 쿡북 식). */
        fun highpass(sampleRateHz: Double, cutoffHz: Double): Biquad {
            val w0 = 2.0 * PI * cutoffHz / sampleRateHz
            val cosw0 = cos(w0)
            val alpha = sin(w0) / (2.0 * Q)
            val b0 = (1.0 + cosw0) / 2.0
            val b1 = -(1.0 + cosw0)
            val b2 = (1.0 + cosw0) / 2.0
            val a0 = 1.0 + alpha
            val a1 = -2.0 * cosw0
            val a2 = 1.0 - alpha
            return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        }
    }
}
