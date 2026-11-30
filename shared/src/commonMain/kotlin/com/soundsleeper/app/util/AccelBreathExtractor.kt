package com.soundsleeper.app.util

import com.soundsleeper.app.platform.AccelChannels
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 가속도(50Hz, g 단위) 에포크에서 **호흡 피처 6열**을 만든다 — 모델의 `breath_input`.
 *
 * 왜 가속도인가(실측 2026-11-24/25): 매트리스 위 폰의 가속도는 흉곽 변위가 만드는 0.1–0.6Hz 미세
 * 움직임을 담는다. 학습은 `preprocess.accel_breath_features`(축별 `build_breath_features` →
 * 에포크마다 quality 최대 축)로 이 6열을 채웠고, 이것만으로 bid 홀드아웃 GBDT macro 0.535 → 0.583,
 * sleep_accel 0.470 → 0.503 이었다. **모델은 초음파 호흡을 본 적이 없다** — 학습 데이터에 초음파가 없다.
 * 그래서 breath_input 은 이 클래스가 채운다.
 *
 * 절차(파이썬과 같은 순서):
 *  1. 축마다 50Hz → 8Hz. `scipy.signal.resample_poly(x, 4, 25)` 와 **같은 FIR**(kaiser β=5, 501탭)을
 *     직전 에포크 꼬리와 이어 인과적으로 돌린다(중심 지연 ≈1.25초는 보정하지 않는다 — 60초 창 통계라 무시할 만하다).
 *  2. 8Hz 샘플을 축별 [BreathFeatureStream] 에 넣는다(첫 샘플 오프셋 + 인과 대역통과 + 60초 추적 창).
 *  3. 에포크 끝에 축별 피처를 계산해 quality 가 가장 높은 축을 고른다.
 *
 * 밤 전체 배치(학습)와의 차이는 오프셋 기준과 FIR 지연뿐이다. 실측(sleep_accel 4명,
 * `ml/experiments/accel_breath_stream_check.py`): 6열 상관 0.87~0.99, 평균 절대차는 각 열 평균의 수 % 이내.
 */
class AccelBreathExtractor {

    private val streams = Array(N_AXES) { BreathFeatureStream() }
    private val tails = Array(N_AXES) { DoubleArray(TAIL_LEN) }

    /**
     * 한 에포크([AccelChannels.WINDOW_SIZE] 샘플, g 단위)를 처리하고 이번 에포크의 호흡 6열을 돌려준다.
     * 샘플 배열의 0/1/2 번째 값이 x/y/z 다.
     */
    fun process(epoch: List<FloatArray>): FloatArray {
        var best: FloatArray? = null
        for (ax in 0 until N_AXES) {
            val x = DoubleArray(epoch.size) { i -> epoch[i].getOrElse(AXES[ax]) { 0f }.toDouble() }
            val (decimated, newTail) = decimate(tails[ax], x)
            tails[ax] = newTail
            for (v in decimated) streams[ax].push(v)
            val f = streams[ax].currentFeatures()
            if (best == null || f[BreathFeatureExtractor.QUALITY_IDX] > best[BreathFeatureExtractor.QUALITY_IDX]) {
                best = f
            }
        }
        return best ?: FloatArray(BreathFeatureExtractor.N_FEATURES)
    }

    fun reset() {
        streams.forEach { it.reset() }
        for (ax in 0 until N_AXES) tails[ax] = DoubleArray(TAIL_LEN)
    }

    companion object {
        private const val N_AXES = 3
        private val AXES = intArrayOf(AccelChannels.CH_ACCEL_X, AccelChannels.CH_ACCEL_Y, AccelChannels.CH_ACCEL_Z)

        /** 50 × 4 / 25 = 8Hz. 파이썬 `Fraction(8/50)`. */
        const val UP = 4
        const val DOWN = 25

        /** `resample_poly` 기본 필터: firwin(2·10·max(up,down)+1, 1/max(up,down), kaiser 5.0) × up. */
        val FIR: DoubleArray = firwinKaiser(2 * 10 * DOWN + 1, 1.0 / DOWN, 5.0).also { h ->
            for (i in h.indices) h[i] *= UP
        }

        /** FIR 이 직전 에포크에서 필요로 하는 입력 샘플 수. 파이썬 검증 스크립트와 같다. */
        val TAIL_LEN: Int = FIR.size / UP + 1

        /**
         * 직전 꼬리 + 이번 입력으로 업샘플(0 삽입) → FIR → DOWN 간격 추출. 이번 입력 구간에 해당하는
         * 출력(len(x)·UP/DOWN 개)과 새 꼬리를 돌려준다. `accel_breath_stream_check.stream_decimate_epoch` 와 같다.
         */
        fun decimate(tail: DoubleArray, x: DoubleArray): Pair<DoubleArray, DoubleArray> {
            val buf = DoubleArray(tail.size + x.size)
            tail.copyInto(buf, 0)
            x.copyInto(buf, tail.size)
            val start = tail.size * UP
            val nOut = x.size * UP / DOWN
            val out = DoubleArray(nOut)
            for (k in 0 until nOut) {
                val t = start + k * DOWN
                var acc = 0.0
                // up[q] 는 q % UP == 0 일 때만 0 이 아니다(= buf[q / UP]).
                var i = t % UP
                while (i < FIR.size && i <= t) {
                    acc += FIR[i] * buf[(t - i) / UP]
                    i += UP
                }
                out[k] = acc
            }
            val newTail = buf.copyOfRange(buf.size - TAIL_LEN, buf.size)
            return out to newTail
        }

        /** `scipy.signal.firwin(numtaps, cutoff, window=("kaiser", beta))` (scale=True, 저역통과). */
        fun firwinKaiser(numtaps: Int, cutoff: Double, beta: Double): DoubleArray {
            val alpha = 0.5 * (numtaps - 1)
            val h = DoubleArray(numtaps) { n ->
                val m = n - alpha
                val s = if (m == 0.0) 1.0 else sin(PI * cutoff * m) / (PI * cutoff * m)
                val r = 2.0 * n / (numtaps - 1) - 1.0
                val w = besselI0(beta * sqrt(1.0 - r * r)) / besselI0(beta)
                cutoff * s * w
            }
            val sum = h.sum()
            for (i in h.indices) h[i] /= sum
            return h
        }

        /** 0차 변형 베셀 함수 — 급수 전개(β=5 범위에서 1e-15 까지 수렴). */
        private fun besselI0(x: Double): Double {
            var sum = 1.0
            var term = 1.0
            val q = x * x / 4.0
            var k = 1
            while (k < 200) {
                term *= q / (k.toDouble() * k)
                sum += term
                if (abs(term) < 1e-17 * sum) break
                k++
            }
            return sum
        }
    }
}
