package com.soundsleeper.app.util

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 호흡 파형에서 에포크(30초)별 호흡 피처 6열을 만든다 — 모델의 세 번째 입력 `breath_input`.
 *
 * `ml/script/preprocess.py` 의 `build_breath_features` 를 그대로 옮긴 것이다. 학습(공개 PSG 의 호흡벨트)과
 * 배포(폰 초음파 도플러)가 **같은 식**으로 계산해야 모델이 배운 "호흡 불규칙 → REM" 같은 관계가 폰에서도
 * 통한다. 식을 바꾸면 반드시 파이썬도 함께 바꾸고 `BreathParityFixture` 를 다시 만든다.
 *
 * 열 순서(`preprocess.BREATH_FEATURE_NAMES` 와 같아야 한다):
 *   0 breath_rate(Hz) · 1 breath_cycle_sd(초) · 2 breath_cycle_cv · 3 breath_amp_cv
 *   4 breath_regularity · 5 breath_quality(게이트)
 *
 * ⚠️ 입력은 **[FS](8Hz) 로 이미 내려온 원(raw) 호흡 파형**이어야 한다. 대역통과한 신호를 넣으면 안 된다 —
 * quality 는 "필터 전 변동 전력 중 호흡 대역의 비율"이라, 이미 걸러진 신호를 넣으면 늘 1 에 가까워져
 * 학습 때와 분포가 달라진다. 파이썬도 8Hz 이하 입력은 데시메이션 없이 그대로 쓰므로 이 경로가 1:1 로 맞는다.
 */
object BreathFeatureExtractor {
    /** 입력 샘플레이트(Hz). 파이썬 `BREATH_FS`. */
    const val FS = 8.0
    const val LO_HZ = 0.1
    const val HI_HZ = 0.6
    const val WINDOW_SEC = 60
    const val EPOCH_SEC = 30
    const val N_FEATURES = 6
    const val QUALITY_IDX = 5

    /** 추적 창 샘플 수(60초 × 8Hz). */
    val WINDOW_SAMPLES: Int = (WINDOW_SEC * FS).roundToInt()

    /** 에포크 샘플 수(30초 × 8Hz). */
    val EPOCH_SAMPLES: Int = (EPOCH_SEC * FS).roundToInt()

    /** 0.6Hz 보다 빠른 피크는 호흡이 아니다. 파이썬 `max(1, round(fs / BREATH_HI_HZ))`. */
    private val MIN_PEAK_DISTANCE: Int = max(1, pyRound(FS / HI_HZ))

    /**
     * `scipy.signal.butter(4, [0.1/4, 0.6/4], btype="band", output="sos")` (fs = 8Hz).
     * 행마다 b0, b1, b2, a0, a1, a2. scipy 1.17.1 로 뽑은 값이다.
     */
    val SOS: Array<DoubleArray> = arrayOf(
        doubleArrayOf(0.0009334986129548443, 0.0018669972259096885, 0.0009334986129548443, 1.0, -1.4663728573102002, 0.5645522274849413),
        doubleArrayOf(1.0, 2.0, 1.0, 1.0, -1.5948071380510374, 0.7789621873061559),
        doubleArrayOf(1.0, -2.0, 1.0, 1.0, -1.835853196622659, 0.8459664612434045),
        doubleArrayOf(1.0, -2.0, 1.0, 1.0, -1.9494198462669217, 0.9557855956784906),
    )

    /**
     * 밤 전체 파형으로 [nEpochs]개 에포크의 피처를 한 번에 만든다. 파이썬 `build_breath_features(sig, 8.0, n)`
     * 과 같은 결과를 낸다(일치 테스트 기준). 신호가 짧으면 뒤 에포크는 전부 0(quality 0)으로 남는다.
     */
    fun computeBatch(signal: DoubleArray, nEpochs: Int): Array<FloatArray> {
        val out = Array(nEpochs) { FloatArray(N_FEATURES) }
        if (signal.size < 2 || signal.none { it.isFinite() }) return out
        val sig = DoubleArray(signal.size) { if (signal[it].isFinite()) signal[it] else 0.0 }
        if (std(sig, 0, sig.size) < 1e-12) return out
        val m0 = mean(sig, 0, sig.size)
        val x = DoubleArray(sig.size) { sig[it] - m0 }
        // 파이썬은 필터 직전에 한 번 더 평균을 뺀다(x - x.mean()). 위에서 이미 뺐으므로 거의 0 이지만 똑같이 한다.
        val m1 = mean(x, 0, x.size)
        val band = SosFilter(SOS).let { f -> DoubleArray(x.size) { f.process(x[it] - m1) } }

        val step = EPOCH_SEC * FS
        for (i in 0 until nEpochs) {
            val end = pyRound((i + 1) * step)
            if (end > band.size) break
            val start = max(0, end - WINDOW_SAMPLES)
            out[i] = featuresForWindow(
                raw = x.copyOfRange(start, end),
                band = band.copyOfRange(start, end),
            )
        }
        return out
    }

    /**
     * 추적 창 하나(최대 60초)의 피처. [raw]는 필터 전 파형, [band]는 같은 구간의 대역통과 결과다.
     * 계산할 수 없는 열은 0 으로 남는다(파이썬의 `continue` 와 같다).
     */
    fun featuresForWindow(raw: DoubleArray, band: DoubleArray): FloatArray {
        val out = FloatArray(N_FEATURES)
        if (band.size < MIN_PEAK_DISTANCE * 3) return out

        // quality — 호흡 대역 전력이 변동 전력(AC)에서 차지하는 비율. 분모에서 평균을 반드시 뺀다.
        val rawMean = mean(raw, 0, raw.size)
        var tot = 0.0
        for (v in raw) tot += (v - rawMean) * (v - rawMean)
        var bnd = 0.0
        for (v in band) bnd += v * v
        if (tot <= 1e-20) return out
        out[QUALITY_IDX] = (bnd / tot).coerceIn(0.0, 1.0).toFloat()

        // 스펙트럼: 주 피크 주파수와 그 주변 집중도
        val nper = min(band.size, 256)
        val (freqs, psd) = welch(band, FS, nper)
        var bandSum = 0.0
        var peakIdx = -1
        for (k in freqs.indices) {
            if (freqs[k] >= LO_HZ && freqs[k] <= HI_HZ) {
                bandSum += psd[k]
                if (peakIdx == -1 || psd[k] > psd[peakIdx]) peakIdx = k
            }
        }
        if (peakIdx == -1 || bandSum <= 1e-20) return out
        val peakF = freqs[peakIdx]
        var nearSum = 0.0
        for (k in freqs.indices) {
            if (freqs[k] >= LO_HZ && freqs[k] <= HI_HZ && abs(freqs[k] - peakF) <= 0.05) nearSum += psd[k]
        }
        out[0] = peakF.toFloat()
        out[4] = (nearSum / bandSum).toFloat()

        // 주기·진폭 통계 — 필터된 신호의 피크 간격과 피크-트로프 진폭
        val prom = 0.25 * std(band, 0, band.size)
        if (prom <= 0) return out
        val peaks = findPeaks(band, MIN_PEAK_DISTANCE, prom)
        if (peaks.size < 3) return out
        val intervals = DoubleArray(peaks.size - 1) { (peaks[it + 1] - peaks[it]) / FS }
        val meanIv = mean(intervals, 0, intervals.size)
        val sdIv = std(intervals, 0, intervals.size)
        out[1] = sdIv.toFloat()
        if (meanIv > 1e-6) out[2] = (sdIv / meanIv).toFloat()
        // 연속 피크 사이의 최저점을 트로프로 보고 진폭을 잰다(파이썬 seg_b[p_k:p_{k+1}] — 끝 제외).
        val amps = DoubleArray(peaks.size - 1) { k ->
            var lo = Double.POSITIVE_INFINITY
            for (j in peaks[k] until peaks[k + 1]) lo = min(lo, band[j])
            band[peaks[k]] - lo
        }
        val meanAmp = mean(amps, 0, amps.size)
        if (meanAmp > 1e-12) out[3] = (std(amps, 0, amps.size) / meanAmp).toFloat()
        return out
    }

    // ── scipy 이식 ───────────────────────────────────────────────────────────

    /**
     * `scipy.signal.welch(x, fs, nperseg=nper)` 기본값과 같다: 주기형 Hann 창, 50% 겹침, 구간별 평균 제거,
     * 단측 밀도 스펙트럼, 구간 평균. 반환은 (주파수, PSD).
     */
    internal fun welch(x: DoubleArray, fs: Double, nper: Int): Pair<DoubleArray, DoubleArray> {
        val noverlap = nper / 2
        val stepSeg = nper - noverlap
        val nSeg = (x.size - noverlap) / stepSeg
        val nFreq = nper / 2 + 1
        val win = DoubleArray(nper) { 0.5 - 0.5 * cos(2.0 * PI * it / nper) }
        var winSq = 0.0
        for (w in win) winSq += w * w
        val scale = 1.0 / (fs * winSq)
        val psd = DoubleArray(nFreq)
        val seg = DoubleArray(nper)
        for (s in 0 until nSeg) {
            val off = s * stepSeg
            val m = mean(x, off, off + nper)
            for (n in 0 until nper) seg[n] = (x[off + n] - m) * win[n]
            for (k in 0 until nFreq) {
                var re = 0.0
                var im = 0.0
                for (n in 0 until nper) {
                    val a = 2.0 * PI * k * n / nper
                    re += seg[n] * cos(a)
                    im -= seg[n] * sin(a)
                }
                var p = (re * re + im * im) * scale
                // 단측: DC 와 (짝수 길이면) 나이퀴스트를 뺀 나머지는 두 배.
                val isNyquist = nper % 2 == 0 && k == nFreq - 1
                if (k != 0 && !isNyquist) p *= 2.0
                psd[k] += p
            }
        }
        if (nSeg > 0) for (k in psd.indices) psd[k] /= nSeg
        val freqs = DoubleArray(nFreq) { it * fs / nper }
        return freqs to psd
    }

    /**
     * `scipy.signal.find_peaks(x, distance=distance, prominence=minProminence)`.
     * scipy 순서 그대로: 국소 최대(평탄 구간은 가운데) → 거리 조건(높은 피크 우선) → prominence 조건.
     */
    internal fun findPeaks(x: DoubleArray, distance: Int, minProminence: Double): IntArray {
        // 1) 국소 최대
        val candidates = ArrayList<Int>()
        var i = 1
        val iMax = x.size - 1
        while (i < iMax) {
            if (x[i - 1] < x[i]) {
                var ahead = i + 1
                while (ahead < iMax && x[ahead] == x[i]) ahead++
                if (x[ahead] < x[i]) {
                    candidates += (i + (ahead - 1)) / 2
                    i = ahead
                }
            }
            i++
        }
        // 2) 거리 조건: 높은 피크부터 보고, 그 주변 distance 안의 낮은 피크를 지운다.
        val n = candidates.size
        val keep = BooleanArray(n) { true }
        val dist = ceil(distance.toDouble()).toInt()
        val order = (0 until n).sortedBy { x[candidates[it]] }
        for (o in order.indices.reversed()) {
            val j = order[o]
            if (!keep[j]) continue
            var k = j - 1
            while (k >= 0 && candidates[j] - candidates[k] < dist) { keep[k] = false; k-- }
            k = j + 1
            while (k < n && candidates[k] - candidates[j] < dist) { keep[k] = false; k++ }
        }
        val afterDistance = candidates.filterIndexed { idx, _ -> keep[idx] }
        // 3) prominence: 양쪽으로 자기보다 높은 값이 나올 때까지의 최저점 중 높은 쪽을 기준으로 잰다.
        return afterDistance.filter { p -> prominence(x, p) >= minProminence }.toIntArray()
    }

    private fun prominence(x: DoubleArray, peak: Int): Double {
        val h = x[peak]
        var leftMin = h
        var i = peak
        while (i >= 0 && x[i] <= h) { if (x[i] < leftMin) leftMin = x[i]; i-- }
        var rightMin = h
        i = peak
        while (i <= x.lastIndex && x[i] <= h) { if (x[i] < rightMin) rightMin = x[i]; i++ }
        return h - max(leftMin, rightMin)
    }

    private fun mean(a: DoubleArray, from: Int, to: Int): Double {
        if (to <= from) return 0.0
        var s = 0.0
        for (k in from until to) s += a[k]
        return s / (to - from)
    }

    /** numpy 기본(ddof = 0) 표준편차. */
    private fun std(a: DoubleArray, from: Int, to: Int): Double {
        if (to <= from) return 0.0
        val m = mean(a, from, to)
        var s = 0.0
        for (k in from until to) s += (a[k] - m) * (a[k] - m)
        return sqrt(s / (to - from))
    }

    /** 파이썬 `round()` — 반올림이 아니라 짝수 쪽으로 붙는 은행가 반올림이다(round(2.5) == 2). */
    private fun pyRound(v: Double): Int {
        val r = kotlin.math.round(v) // Kotlin round 도 half-even 이다.
        return r.toInt()
    }
}

/** `scipy.signal.sosfilt` 와 같은 2차 구간 직렬 필터(직접형 II 전치). 상태를 들고 한 샘플씩 처리한다. */
class SosFilter(private val sos: Array<DoubleArray>) {
    private val z1 = DoubleArray(sos.size)
    private val z2 = DoubleArray(sos.size)

    fun process(input: Double): Double {
        var x = input
        for (s in sos.indices) {
            val c = sos[s]
            val y = c[0] * x + z1[s]
            z1[s] = c[1] * x - c[4] * y + z2[s]
            z2[s] = c[2] * x - c[5] * y
            x = y
        }
        return x
    }

    fun reset() {
        z1.fill(0.0)
        z2.fill(0.0)
    }
}

/**
 * 측정 중 실시간 계산용. 8Hz 원 호흡 파형을 한 샘플씩 받아 30초 에포크마다 피처 6열을 낸다.
 *
 * [BreathFeatureExtractor.computeBatch] 와 다른 점은 하나다: 밤 전체 평균을 미리 알 수 없으므로, 첫 샘플
 * 값을 오프셋으로 빼고 필터를 돌린다(초음파 위상은 임의의 절대값에서 시작한다). 대역통과가 DC 를 지우므로
 * 차이는 시작 직후 필터 과도 구간에만 남고, quality 의 분모는 창마다 그 창의 평균을 다시 뺀다.
 */
class BreathFeatureStream {
    private val filter = SosFilter(BreathFeatureExtractor.SOS)
    private val window = BreathFeatureExtractor.WINDOW_SAMPLES
    private val rawRing = DoubleArray(window)
    private val bandRing = DoubleArray(window)
    private var count = 0L
    private var offset: Double? = null

    /** 8Hz 샘플 하나를 넣는다. */
    fun push(sample: Double) {
        val v = if (sample.isFinite()) sample else 0.0
        val base = offset ?: v.also { offset = it }
        val x = v - base
        val idx = (count % window).toInt()
        rawRing[idx] = x
        bandRing[idx] = filter.process(x)
        count++
    }

    /** 지금까지의 추적 창(최대 60초)으로 피처를 계산한다. 샘플이 모자라면 전부 0. */
    fun currentFeatures(): FloatArray {
        val n = min(count, window.toLong()).toInt()
        if (n == 0) return FloatArray(BreathFeatureExtractor.N_FEATURES)
        val start = ((count - n) % window).toInt()
        val raw = DoubleArray(n) { rawRing[(start + it) % window] }
        val band = DoubleArray(n) { bandRing[(start + it) % window] }
        return BreathFeatureExtractor.featuresForWindow(raw, band)
    }

    fun reset() {
        filter.reset()
        rawRing.fill(0.0)
        bandRing.fill(0.0)
        count = 0
        offset = null
    }
}
