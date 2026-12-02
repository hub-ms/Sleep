package com.soundsleeper.app.util

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 가속도 심탄도(BCG) — 밤 전체 가속도(g, 50Hz)에서 에포크별 심박 4열과 모델 입력용 심박 스칼라 6열을 만든다.
 *
 * `ml/script/bcg_device.py`(= `bcg.py` + 밤 단위 + 2^k 0패딩 힐베르트)와 `cardioresp.hr_scalars_from_c` →
 * `preprocess.build_hr_scalars` 를 그대로 옮겼다. 식을 바꾸면 파이썬도 바꾸고
 * `python ml/script/feature_model7.py fixture` 로 `BcgFixture` 를 다시 만든다(`BcgParityTest`).
 *
 * 밤 전체 필터(영위상)·힐베르트·밤 중앙값을 쓰므로 **측정이 끝난 뒤 한 번** 계산한다
 * (`SleepAnalyzer.finalizeHypnogram`). 10시간이면 샘플 180만 개 — FFT 2^21 점, 피크 메모리 약 70MB.
 *
 * C 열: [bcg_hr, bcg_quality, bcg_rmssd, bcg_hr_rel]
 * CH 열: [hr_dbpm, hr_var5, hr_rel, hr_var15, hr_rmssd, hr_available]
 */
object BcgExtractor {
    const val FS = 50.0
    const val EPOCH_SAMPLES = 1500
    const val N_C = 4
    const val N_HR = 6
    private const val HR_WIN = 20.0
    private const val LAG_MIN = 0.4
    private const val LAG_MAX = 1.5
    private const val HR_VAR_LOOKBACK = 5
    private const val HR_VAR15_LOOKBACK = 15
    private const val HR_RMSSD_LOOKBACK = 11

    /** scipy butter(4, [4, 15], 'band', fs=50, output='sos') 와 sosfilt_zi, sosfiltfilt 기본 padlen. */
    private val SOS_HEART = arrayOf(
        doubleArrayOf(0.0629009448549965, 0.125801889709993, 0.0629009448549965, 1.0, 0.01124862508709166, 0.13595948897214744),
        doubleArrayOf(1.0, -2.0, 1.0, 1.0, -1.060644232460466, 0.35660989716067387),
        doubleArrayOf(1.0, 2.0, 1.0, 1.0, 0.4504542845591476, 0.5916721744253899),
        doubleArrayOf(1.0, -2.0, 1.0, 1.0, -1.536116561201762, 0.7666215999361102),
    )
    private val ZI_HEART = arrayOf(
        doubleArrayOf(0.15641739532804183, 0.03308253540149102),
        doubleArrayOf(-0.2193183401830384, 0.21931834018303834),
        doubleArrayOf(0.0, -0.0),
        doubleArrayOf(-0.0, 0.0),
    )
    private const val PAD_HEART = 27

    /** scipy butter(2, [0.7, 3], 'band', fs=50, output='sos'). */
    private val SOS_ENV = arrayOf(
        doubleArrayOf(0.017260450615417283, 0.034520901230834566, 0.017260450615417283, 1.0, -1.6357754248619487, 0.7307681364672951),
        doubleArrayOf(1.0, -2.0, 1.0, 1.0, -1.8998454606586108, 0.9093607090300789),
    )
    private val ZI_ENV = arrayOf(
        doubleArrayOf(0.7095511257138064, -0.5138702905815467),
        doubleArrayOf(-0.7268115763292224, 0.7268115763292224),
    )
    private const val PAD_ENV = 15

    /**
     * 한 밤의 가속도 세 축(g, 각 길이 nEpochs × 1500) → (nEpochs × 4) C 열(float32 값, 파이썬 out 과 같은 정밀도).
     * 신호가 필터 패딩보다 짧으면 전부 0.
     */
    fun bcgNight(ax: FloatArray, ay: FloatArray, az: FloatArray, nEpochs: Int): Array<FloatArray> {
        val out = Array(nEpochs) { FloatArray(N_C) }
        val n = nEpochs * EPOCH_SAMPLES
        if (nEpochs == 0 || ax.size < n || ay.size < n || az.size < n || n <= 3 * PAD_HEART) return out
        val e = envelope(ax, ay, az, n)
        val spe = EPOCH_SAMPLES
        val half = (HR_WIN * FS / 2).toInt()
        val lo = (LAG_MIN * FS).toInt()
        val hi = (LAG_MAX * FS).toInt()
        val win = DoubleArray(hi - lo + 1)
        for (i in 0 until nEpochs) {
            val c = i * spe + spe / 2
            val from = max(0, c - half)
            val to = min(n, c + half)
            val len = to - from
            if (len < hi * 3) continue
            val seg = DoubleArray(len)
            var m = 0.0
            for (k in 0 until len) m += e[from + k]
            m /= len
            var den = 0.0
            for (k in 0 until len) { seg[k] = e[from + k] - m; den += seg[k] * seg[k] }
            if (den <= 1e-20) continue
            for (lag in lo..hi) {
                var s = 0.0
                for (t in 0 until len - lag) s += seg[t + lag] * seg[t]
                win[lag - lo] = s / den
            }
            var kBest = 0
            for (k in 1 until win.size) if (win[k] > win[kBest]) kBest = k
            val lagSec = (lo + kBest) / FS
            out[i][0] = (60.0 / lagSec).toFloat()
            out[i][1] = max(win[kBest], 0.0).toFloat()
            val pk = BreathFeatureExtractor.findPeaks(seg, max(1, (0.6 * lagSec * FS).toInt()), Double.NEGATIVE_INFINITY)
            val iv = ArrayList<Double>()
            for (k in 1 until pk.size) {
                val v = (pk[k] - pk[k - 1]) / FS
                if (v >= LAG_MIN && v <= LAG_MAX) iv += v
            }
            if (iv.size >= 3) {
                var s = 0.0
                for (k in 1 until iv.size) { val d = iv[k] - iv[k - 1]; s += d * d }
                out[i][2] = sqrt(s / (iv.size - 1)).toFloat()
            }
        }
        // hr_rel = HR / (품질 상위 절반 에포크 HR 중앙값). 파이썬 out 은 float32 라 float 로 계산한다.
        val q = FloatArray(nEpochs) { out[it][1] }
        val good = if (nEpochs > 1) {
            val thr = quantileF(q, 0.5)
            BooleanArray(nEpochs) { q[it] > thr }
        } else BooleanArray(nEpochs) { q[it] > 0f }
        val goodHr = (0 until nEpochs).filter { good[it] }.map { out[it][0] }.toFloatArray()
        val ref = if (goodHr.isNotEmpty()) quantileF(goodHr, 0.5) else 0f
        if (ref > 0f) for (i in 0 until nEpochs) out[i][3] = out[i][0] / ref
        return out
    }

    /** cardioresp.hr_scalars_from_c: 품질 하위 절반·0 이하 심박을 결측으로 두고 build_hr_scalars. */
    fun hrScalarsFromC(c: Array<FloatArray>): Array<FloatArray> {
        val n = c.size
        val hr = DoubleArray(n) { Double.NaN }
        if (n > 0 && c.any { it[1] > 0f }) {
            val q = FloatArray(n) { c[it][1] }
            val thr = quantileF(q, 0.5)
            for (i in 0 until n) {
                val v = c[i][0].toDouble()
                hr[i] = if (q[i] < thr || v <= 0.0) Double.NaN else v
            }
        }
        return buildHrScalars(hr)
    }

    /** preprocess.build_hr_scalars — 모든 창은 인과적(과거만), 결측은 값 0·플래그 0. */
    fun buildHrScalars(bpm: DoubleArray): Array<FloatArray> {
        val n = bpm.size
        val out = Array(n) { FloatArray(N_HR) }
        if (n == 0) return out
        val diff = DoubleArray(n) { Double.NaN }
        for (i in 1 until n) if (bpm[i].isFinite() && bpm[i - 1].isFinite()) diff[i] = bpm[i] - bpm[i - 1]
        val past = ArrayList<Double>()
        for (i in 0 until n) {
            if (bpm[i].isFinite()) past += bpm[i]
            val var5 = stdFinite(bpm, i - HR_VAR_LOOKBACK + 1, i)
            if (!var5.isFinite()) continue           // 가용 판정은 var5 기준
            val var15 = stdFinite(bpm, i - HR_VAR15_LOOKBACK + 1, i)
            var rmssd = Double.NaN
            run {
                var s = 0.0
                var k = 0
                for (j in max(0, i - HR_RMSSD_LOOKBACK + 1)..i) if (diff[j].isFinite()) { s += diff[j] * diff[j]; k++ }
                if (k >= 2) rmssd = sqrt(s / k)
            }
            var rel = Double.NaN
            if (past.isNotEmpty() && bpm[i].isFinite()) {
                val med = quantileD(past.toDoubleArray(), 0.5)
                if (med > 0) rel = bpm[i] / med
            }
            val dbpm = if (diff[i].isFinite()) abs(diff[i]) else Double.NaN
            val vals = doubleArrayOf(dbpm, var5, rel, var15, rmssd)
            for (k in vals.indices) out[i][k] = if (vals[k].isFinite()) vals[k].toFloat() else 0f
            out[i][N_HR - 1] = 1f
        }
        return out
    }

    // ── 내부 ────────────────────────────────────────────────────────────────

    /** 세 축 4–15Hz 영위상 대역통과 → 크기 → 평균 제거 → |힐베르트|(2^k 0패딩) → 0.7–3Hz 영위상 대역통과. */
    private fun envelope(ax: FloatArray, ay: FloatArray, az: FloatArray, n: Int): DoubleArray {
        val mag = DoubleArray(n)
        val buf = DoubleArray(n)
        for (axis in arrayOf(ax, ay, az)) {
            var m = 0.0
            for (i in 0 until n) m += axis[i].toDouble()
            m /= n
            for (i in 0 until n) buf[i] = axis[i].toDouble() - m
            val b = sosFiltFilt(SOS_HEART, ZI_HEART, PAD_HEART, buf)
            for (i in 0 until n) mag[i] += b[i] * b[i]
        }
        var m = 0.0
        for (i in 0 until n) { mag[i] = sqrt(mag[i]); m += mag[i] }
        m /= n
        for (i in 0 until n) mag[i] -= m
        val env = hilbertAbs(mag)
        return sosFiltFilt(SOS_ENV, ZI_ENV, PAD_ENV, env)
    }

    /** scipy.signal.hilbert(x, N=2^ceil(log2 n)) 의 절댓값, 앞 n 개. */
    internal fun hilbertAbs(x: DoubleArray): DoubleArray {
        val n = x.size
        var size = 1
        while (size < n) size = size shl 1
        val re = DoubleArray(size)
        val im = DoubleArray(size)
        x.copyInto(re)
        fft(re, im, inverse = false)
        // h: 0 과 N/2 는 1, 1..N/2-1 은 2, 나머지 0
        for (k in 1 until size / 2) { re[k] *= 2.0; im[k] *= 2.0 }
        for (k in size / 2 + 1 until size) { re[k] = 0.0; im[k] = 0.0 }
        fft(re, im, inverse = true)
        return DoubleArray(n) { sqrt(re[it] * re[it] + im[it] * im[it]) }
    }

    /** 제자리 radix-2 복소 FFT(크기 2^k). inverse 면 1/N 을 곱한다. */
    internal fun fft(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        val sign = if (inverse) 1.0 else -1.0
        val half = n / 2
        val cosT = DoubleArray(half) { cos(2 * PI * it / n) }
        val sinT = DoubleArray(half) { sign * sin(2 * PI * it / n) }
        var len = 2
        while (len <= n) {
            val step = n / len
            val h = len / 2
            var i = 0
            while (i < n) {
                for (k in 0 until h) {
                    val wr = cosT[k * step]
                    val wi = sinT[k * step]
                    val a = i + k
                    val b = a + h
                    val xr = re[b] * wr - im[b] * wi
                    val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr; im[b] = im[a] - xi
                    re[a] += xr; im[a] += xi
                }
                i += len
            }
            len = len shl 1
        }
        if (inverse) for (i in 0 until n) { re[i] /= n; im[i] /= n }
    }

    /** scipy.signal.sosfiltfilt(sos, x) 기본값(padtype='odd', padlen, sosfilt_zi 초기 상태). */
    internal fun sosFiltFilt(sos: Array<DoubleArray>, zi: Array<DoubleArray>, padlen: Int, x: DoubleArray): DoubleArray {
        val n = x.size
        val ext = DoubleArray(n + 2 * padlen)
        for (k in 0 until padlen) ext[k] = 2 * x[0] - x[padlen - k]
        x.copyInto(ext, padlen)
        for (k in 0 until padlen) ext[padlen + n + k] = 2 * x[n - 1] - x[n - 2 - k]
        sosFiltInPlace(sos, zi, ext, forward = true)
        sosFiltInPlace(sos, zi, ext, forward = false)
        return ext.copyOfRange(padlen, padlen + n)
    }

    /** 직접형 II 전치 sosfilt, 초기 상태 = zi × (처리 방향의) 첫 샘플. */
    private fun sosFiltInPlace(sos: Array<DoubleArray>, zi: Array<DoubleArray>, a: DoubleArray, forward: Boolean) {
        val first = if (forward) a[0] else a[a.size - 1]
        val z1 = DoubleArray(sos.size) { zi[it][0] * first }
        val z2 = DoubleArray(sos.size) { zi[it][1] * first }
        val idx = if (forward) a.indices else a.indices.reversed()
        for (t in idx) {
            var x = a[t]
            for (s in sos.indices) {
                val c = sos[s]
                val y = c[0] * x + z1[s]
                z1[s] = c[1] * x - c[4] * y + z2[s]
                z2[s] = c[2] * x - c[5] * y
                x = y
            }
            a[t] = x
        }
    }

    private fun stdFinite(a: DoubleArray, from: Int, to: Int): Double {
        var s = 0.0
        var k = 0
        for (j in max(0, from)..to) if (a[j].isFinite()) { s += a[j]; k++ }
        if (k < 2) return Double.NaN
        val m = s / k
        var v = 0.0
        for (j in max(0, from)..to) if (a[j].isFinite()) v += (a[j] - m) * (a[j] - m)
        return sqrt(v / k)
    }

    /** numpy.quantile 기본(linear). */
    private fun quantileD(values: DoubleArray, q: Double): Double {
        val s = values.copyOf().also { it.sort() }
        return SleepFeatureModel.quantile(s, q)
    }

    /** float32 배열의 numpy.quantile(linear) — 결과도 float32. */
    private fun quantileF(values: FloatArray, q: Double): Float {
        val s = values.copyOf().also { it.sort() }
        val pos = (s.size - 1) * q
        val lo = pos.toInt()
        val hi = min(lo + 1, s.size - 1)
        val frac = (pos - lo).toFloat()
        return s[lo] + (s[hi] - s[lo]) * frac
    }

}
