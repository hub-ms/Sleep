package com.soundsleeper.app.util

/**
 * `sleep_model.tflite`(밤 단위 피처 GBDT + REM/Light 판별기, 입력 계약 7)의 **입력 피처**를 만든다. 분류는 TFLite 가 한다.
 *
 * `ml/script/feature_model7.py` 의 `night_features7` 과 **같은 열 순서·같은 수식**이어야 한다
 * (`SleepFeatureModelParityTest` 가 `BcgFixture` 로 지킨다).
 *
 * 피처(에포크마다):
 *   x    = 스칼라 원값 12열(SCALAR_NAMES 0~11: 활동 5 · time · cycle sin/cos · gravity 3 · tilt)
 *          + 가속도 호흡 6열 + BCG 심박 6열([BcgExtractor.hrScalarsFromC]) = 24열
 *   z    = (x − 밤 중앙값) / (밤 IQR + 1e-6)                                      24열
 *   base = [x | z]                                                                48열
 *   out  = [base | trail11 | trail41 | trail121 | lead11 | lead41 | lead121](base)  336열
 *   trail w = 현재 포함 과거 w 에포크 평균, lead w = 현재 포함 미래 w 에포크 평균(밤 끝에선 있는 만큼).
 *   분위수는 numpy 기본(linear 보간)과 같다.
 *
 * 밤 전체를 넣으면 최종 수면도용(bid 홀드아웃 macro 0.696), 지금까지의 이력만 넣으면 실시간 근사가 된다
 * (그때는 미래 창·밤 통계가 아직 불완전하고, 심박은 밤이 끝나야 계산되므로 0(가용 플래그 0)으로 넣는다).
 */
object SleepFeatureModel {
    val SCALAR_IDX = IntArray(12) { it }
    val WINDOWS = intArrayOf(11, 41, 121)
    const val N_BREATH = 6
    const val N_HR = BcgExtractor.N_HR
    val N_BASE = SCALAR_IDX.size + N_BREATH + N_HR
    val N_FEATURES = 2 * N_BASE * (1 + 2 * WINDOWS.size)

    /**
     * 에포크 순서의 스칼라 원값(19열)·호흡 6열·심박 6열 → 에포크 × [N_FEATURES] 피처.
     * [hr] 가 null(실시간 근사)이거나 짧으면 그 에포크 심박은 0(가용 플래그 0 = "심박 없음")이다.
     */
    fun nightFeatures(scalars: List<FloatArray>, breath: List<FloatArray>, hr: List<FloatArray>? = null): List<DoubleArray> {
        val n = minOf(scalars.size, breath.size)
        if (n == 0) return emptyList()
        val x = Array(n) { t ->
            DoubleArray(N_BASE) { j ->
                val v = when {
                    j < SCALAR_IDX.size -> scalars[t].getOrElse(SCALAR_IDX[j]) { 0f }
                    j < SCALAR_IDX.size + N_BREATH -> breath[t].getOrElse(j - SCALAR_IDX.size) { 0f }
                    else -> hr?.getOrNull(t)?.getOrElse(j - SCALAR_IDX.size - N_BREATH) { 0f } ?: 0f
                }
                if (v.isFinite()) v.toDouble() else 0.0
            }
        }
        val med = DoubleArray(N_BASE)
        val iqr = DoubleArray(N_BASE)
        for (j in 0 until N_BASE) {
            val col = DoubleArray(n) { x[it][j] }.also { it.sort() }
            med[j] = quantile(col, 0.5)
            iqr[j] = quantile(col, 0.75) - quantile(col, 0.25)
        }
        val base = Array(n) { t ->
            DoubleArray(2 * N_BASE) { j ->
                if (j < N_BASE) x[t][j] else (x[t][j - N_BASE] - med[j - N_BASE]) / (iqr[j - N_BASE] + 1e-6)
            }
        }
        val parts = mutableListOf(base)
        for (w in WINDOWS) parts += windowMean(base, w, forward = false)
        for (w in WINDOWS) parts += windowMean(base, w, forward = true)
        return List(n) { t ->
            val out = DoubleArray(N_FEATURES)
            var k = 0
            for (p in parts) for (v in p[t]) out[k++] = v
            out
        }
    }

    /** numpy.percentile 기본(linear): 정렬된 배열에서 (n-1)·q 위치를 선형 보간. */
    internal fun quantile(sorted: DoubleArray, q: Double): Double {
        val pos = (sorted.size - 1) * q
        val lo = pos.toInt()
        val hi = minOf(lo + 1, sorted.size - 1)
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (pos - lo)
    }

    /** forward=false: 현재 포함 과거 w 평균(trailing), true: 현재 포함 미래 w 평균(leading). */
    internal fun windowMean(a: Array<DoubleArray>, w: Int, forward: Boolean): Array<DoubleArray> {
        val n = a.size
        val d = a[0].size
        val cum = Array(n + 1) { DoubleArray(d) }
        val order = if (forward) (n - 1 downTo 0) else (0 until n)
        var k = 0
        for (t in order) {
            for (j in 0 until d) cum[k + 1][j] = cum[k][j] + a[t][j]
            k++
        }
        val out = Array(n) { DoubleArray(d) }
        for (i in 1..n) {
            val lo = maxOf(i - w, 0)
            val t = if (forward) n - i else i - 1
            for (j in 0 until d) out[t][j] = (cum[i][j] - cum[lo][j]) / (i - lo)
        }
        return out
    }
}
