package com.soundsleeper.app.util

import kotlin.math.exp
import kotlin.math.ln

/**
 * epoch 별 클래스 확률 시퀀스를 **하나의 일관된 히프노그램**으로 디코딩한다.
 *
 * 왜 필요한가: 모델은 각 epoch 의 확률만 내놓고, 지금까지 앱은 그걸 epoch 마다 독립적으로
 * argmax 했다. 그러면 확률이 비등한 구간에서 단계가 30초 단위로 튀고(Deep↔REM 같은
 * 생리학적으로 불가능한 전이까지), 사용자가 보는 수면그래프가 톱니처럼 된다.
 * 학습 쪽에는 이 역할을 하는 CRF 가 있지만 .tflite 로 나가지 않아(convert.py 가 Softmax 만
 * 씌운다) 기기에서는 제약이 통째로 빠져 있었다.
 *
 * **`ml/script/postprocess.py` 의 `decode_full` 과 같은 순서·같은 수식이어야 한다.**
 * 보고하는 성능 수치가 그 체인으로 나오기 때문이다. 순서는 이렇다:
 *
 *  1. **클래스 바이어스** — `p * exp(bias)` 후 재정규화. argmax 가 못 뽑는 클래스를 끌어올린다.
 *  2. **시간 prior** — 밤 경과시간 버킷별 배수를 곱한다. 확률 단계에서 적용해야 뒤의
 *     Viterbi 가 교정된 확률 위에서 돈다(경로를 고른 뒤에 곱하면 의미가 없다).
 *  3. **Viterbi** — 온도로 평탄화한 전이확률로 전체 시퀀스의 최적 경로를 찾는다.
 *     불가능한 전이는 [SleepStageTransitions.maskImpossible]로 0이 되어 배제된다.
 *  4. **최소 지속시간** → 5. **REM 잠복기** → 6. **윈도 다수결 롤백**
 *
 * ⚠️ 1·2·6 은 오랫동안 기기에 **없었다**. 그 상태는 시간 prior = 0 설정과 같고,
 * 실측상 가장 나쁜 조합이다(fold 0: macro F1 0.3456 / REM F1 **0.000** vs 보고 0.4704 / 0.350).
 * `SleepHypnogramDecoderTest` 의 파리티 fixture 가 파이썬과의 일치를 지킨다.
 */
class SleepHypnogramDecoder(
    transitionMatrix: Array<FloatArray> = SleepStageTransitions.DEFAULT_MATRIX,
    private val minRunEpochs: IntArray = SleepStageTransitions.MIN_RUN_EPOCHS,
    private val remLatencyEpochs: Int = SleepStageTransitions.REM_LATENCY_EPOCHS,
    private val timePrior: Array<FloatArray>? = SleepStageTransitions.DEFAULT_TIME_PRIOR,
    private val timePriorStrength: Float = SleepStageTransitions.TIME_PRIOR_STRENGTH,
    private val classBias: FloatArray = SleepStageTransitions.DEFAULT_CLASS_BIAS,
    private val decodeTemperature: Float = SleepStageTransitions.DECODE_TEMPERATURE,
    private val majorityWindow: Int = SleepStageTransitions.MAJORITY_WINDOW,
    private val useViterbi: Boolean = SleepStageTransitions.USE_VITERBI,
) {
    private val nClasses: Int = transitionMatrix.size

    /**
     * 로그 전이확률. 0 확률은 -무한대 대신 아주 작은 값으로 둬서 NaN 전파를 막는다.
     * 온도 평탄화를 **먼저** 하고 그 다음 불가능 전이를 막는다 — 파이썬도 같은 순서다
     * (`flatten_transitions` 뒤에 `viterbi` 안에서 `mask_impossible`).
     */
    private val logTransition: Array<FloatArray> =
        SleepStageTransitions.maskImpossible(
            SleepStageTransitions.flattenTransitions(transitionMatrix, decodeTemperature)
        ).map { row ->
            FloatArray(row.size) { i -> safeLog(row[i]) }
        }.toTypedArray()

    /**
     * [probabilities] = epoch 순서대로의 클래스 확률(각 FloatArray 길이 = 클래스 수).
     * [timeFeatures] = 같은 길이의 밤 경과시간 비율(0~1). null 이면 시간 prior 를 건너뛴다.
     * 반환: 같은 길이의 클래스 인덱스 배열. 빈 입력이면 빈 배열.
     */
    fun decode(probabilities: List<FloatArray>, timeFeatures: List<Float>?): IntArray {
        if (probabilities.isEmpty()) return IntArray(0)
        // 1·2 단계는 확률을 바꾼다. 원본 리스트를 건드리지 않도록 복사본에 적용한다.
        var p = applyClassBias(probabilities)
        p = applyTimePrior(p, timeFeatures)
        // Viterbi 는 켜고 끌 수 있다 — 파이썬 `decode_full(use_viterbi=...)` 와 같다.
        // 끄면 그 자리에서 epoch 단위 argmax 를 하고, 뒤의 규칙 단계는 그대로 돈다.
        // 왜 스위치가 필요한가(bidsleep 홀드아웃 / 심박 없는 폰 조건 실측, 같은 모델·
        // 같은 바이어스): viterbi **off** 최소클래스 F1 0.4222 / macro 0.4955,
        // **on** 0.2466 / 0.4738. 방출확률이 약할 때 자기전이 질량이 구간을 과도하게
        // 늘려 REM 을 먹어 버린다. 체크포인트마다 뒤집히므로 값으로 고정하지 않고
        // 스윕 결과를 [SleepStageTransitions.USE_VITERBI] 에 반영한다.
        val path = if (useViterbi) viterbi(p) else argmaxPath(p)
        applyMinimumRunLength(path)
        applyRemLatency(path)
        applyMajorityRollback(path)
        // ⚠️ **반드시 다수결 뒤에** 온다 — 다수결이 Viterbi 가 끼워 넣은 Light 브리지를
        // 지워 Deep↔REM 인접을 되살리기 때문이다. 자세한 근거는 아래 함수 주석.
        enforceStageBridge(path)
        return path
    }

    /**
     * 시간 정보 없이 디코딩한다 — 시간 prior 만 빠진다.
     * ⚠️ 가능하면 쓰지 말 것. 시간 prior 는 실측상 **가장 큰 단일 레버**다
     * (REM F1 0.000 → 0.156, macro F1 0.3151 → 0.3556). 호출부가 `time_feature` 를
     * 이미 계산해 두고 있다면 반드시 위 오버로드를 쓴다.
     */
    fun decode(probabilities: List<FloatArray>): IntArray = decode(probabilities, null)

    /**
     * 실시간 경로용 — 지금까지 쌓인 확률 전체를 디코딩하고 **마지막 epoch 의 단계**만 돌려준다.
     *
     * 매 epoch 전체를 다시 디코딩해도 비용은 `epoch수 × 4 × 4` 라 10시간 측정(1200 epoch)에도
     * 2만 번의 곱셈 수준이라 무시할 만하다. 과거 구간의 추정이 뒤늦게 좋아지는 것도 이득이다
     * (세션이 끝나면 [decode]가 전체를 다시 확정한다).
     */
    fun decodeLatest(probabilities: List<FloatArray>, timeFeatures: List<Float>?): Int {
        val path = decode(probabilities, timeFeatures)
        return if (path.isEmpty()) SleepStageTransitions.WAKE else path[path.size - 1]
    }

    /** 시간 정보 없는 실시간 경로. [decode] 의 1인자 오버로드와 같은 주의사항이 적용된다. */
    fun decodeLatest(probabilities: List<FloatArray>): Int = decodeLatest(probabilities, null)

    /**
     * 클래스별 로그 바이어스를 곱하고 행을 재정규화한다 — `p * exp(bias)`.
     *
     * 왜 맨 앞인가: 뒤의 시간 prior·Viterbi 가 **교정된 확률 위에서** 돌아야 한다.
     * argmax 뒤에 붙이면 디코더가 이미 버린 클래스를 되살릴 수 없다.
     * 바이어스가 전부 0 이면 아무것도 하지 않고 원본을 그대로 돌려준다.
     */
    private fun applyClassBias(probabilities: List<FloatArray>): List<FloatArray> {
        if (classBias.all { it == 0f }) return probabilities
        return probabilities.map { row ->
            val out = FloatArray(row.size) { i ->
                row[i] * exp(classBias.getOrElse(i) { 0f }.toDouble()).toFloat()
            }
            normalizeInPlace(out)
            out
        }
    }

    /**
     * 밤 경과시간 버킷별 배수를 곱하고 재정규화한다.
     *
     * 배수는 `1 + strength * (표 − 1)` 로 1.0 쪽으로 당긴다 — 표가 적은 피험자에서
     * 추정된 값이라 그대로 쓰면 과적합한다. strength 0.5 가 전수 스윕의 최적값이다.
     *
     * [timeFeatures] 가 없거나 표가 없으면 **건너뛴다**(폴백으로 밤을 2등분하지 않는다 —
     * 실시간 경로에서는 밤 전체 길이를 알 수 없고, 파이썬의 2등분 폴백은 구버전 run
     * 호환용이라 기기에서 흉내 내면 오히려 어긋난다).
     */
    private fun applyTimePrior(
        probabilities: List<FloatArray>,
        timeFeatures: List<Float>?,
    ): List<FloatArray> {
        val table = timePrior
        if (table.isNullOrEmpty() || timeFeatures == null ||
            timeFeatures.size < probabilities.size || timePriorStrength == 0f
        ) {
            return probabilities
        }
        val nBuckets = table.size
        return probabilities.mapIndexed { i, row ->
            // 경과시간 비율(0~1)을 버킷 인덱스로. 양끝은 범위 안으로 clamp 한다.
            val raw = (timeFeatures[i] * nBuckets).toInt()
            val bucket = raw.coerceIn(0, nBuckets - 1)
            val mult = table[bucket]
            val out = FloatArray(row.size) { c ->
                row[c] * (1f + timePriorStrength * (mult.getOrElse(c) { 1f } - 1f))
            }
            normalizeInPlace(out)
            out
        }
    }

    /** 합이 1 이 되도록 제자리 정규화. 합이 0 이면 균등분포로 되돌린다. */
    private fun normalizeInPlace(row: FloatArray) {
        var sum = 0f
        for (v in row) sum += v
        if (sum <= 1e-12f) {
            row.fill(1f / row.size)
        } else {
            for (i in row.indices) row[i] = row[i] / sum
        }
    }

    /**
     * 창 안에서 **혼자만 다른** epoch 를 창의 최빈 단계로 되돌린다.
     * `postprocess.apply_majority_rollback` 과 같은 조건이다 — 자기 자신이 창에서
     * 유일하게 다른 값일 때만 바꾼다(정상 전이를 지우지 않으려고).
     *
     * ⚠️ 판정은 **원본 경로**를 보고 하고 쓰기는 사본에 한다. 제자리로 고치면 앞쪽
     * 변경이 뒤쪽 창의 최빈값을 바꿔 파이썬과 결과가 갈린다.
     */
    /**
     * Deep↔REM 직접 인접을 Light 한 epoch 로 끊는다 — **디코딩 체인의 마지막 단계**.
     * 파이썬 `postprocess.enforce_stage_bridge` 와 같은 규칙이다.
     *
     * ⚠️ 왜 마지막에 또 필요한가 — 실측으로 드러난 버그다. Viterbi 는 이 전이를 제대로
     * 막는다. 전이행렬의 Deep→REM 이 0 이라 **Light 를 한 epoch 끼워 넣어** 우회한다
     * (Deep 30개 + REM 30개를 강하게 주장하는 입력에서 Viterbi 경로가
     * `...2222221 3333333...`). 그런데 바로 다음 단계인 [applyMajorityRollback] 이
     * 창 5 안에서 혼자 다른 그 Light 1개를 "튀는 값"으로 보고 지워 버려,
     * **생리학적으로 불가능한 Deep→REM 인접이 되살아났다**(최종 경로 index 30 에 2→3).
     * 즉 뒤 단계가 앞 단계의 제약을 되돌리고 있었다. 파이썬도 **같이** 틀렸고
     * (양쪽에서 동일하게 재현) 같이 고쳤다.
     *
     * 또 하나: [SleepStageTransitions.maskImpossible] 의 0 은 Viterbi 로그 공간에서
     * **-무한대가 아니라 [safeLog] 바닥값(약 −27.63)의 유한한 벌점**이다. 한쪽을 아주
     * 강하게 주장하는 긴 구간에서는 벌점을 한 번 내는 쪽이 수십 epoch 를 틀리는 것보다
     * 싸서 Viterbi 자체가 전이를 허용할 수도 있다. 그 경우까지 여기서 걷어낸다.
     *
     * 규칙: 왼쪽에서 오른쪽으로 훑어 Deep↔REM 인접을 만나면 **뒤쪽 epoch 를 Light 로**
     * 바꾼다. 그러면 (앞, Light) 와 (Light, 뒤) 가 둘 다 허용 전이라 한 번만 훑으면 끝난다.
     */
    private fun enforceStageBridge(path: IntArray) {
        for (i in 1 until path.size) {
            val a = path[i - 1]
            val b = path[i]
            val isDeepRem = (a == SleepStageTransitions.DEEP && b == SleepStageTransitions.REM) ||
                (a == SleepStageTransitions.REM && b == SleepStageTransitions.DEEP)
            if (isDeepRem) path[i] = SleepStageTransitions.LIGHT
        }
    }

    /** 짧게 튄 단계를 주변 창의 다수 단계로 되돌린다(한두 epoch짜리 깜빡임 제거). */
    private fun applyMajorityRollback(path: IntArray) {
        if (path.size < majorityWindow) return
        val src = path.copyOf()
        val half = majorityWindow / 2
        val counts = IntArray(nClasses)
        for (i in src.indices) {
            counts.fill(0)
            for (k in -half..half) {
                // 바깥은 가장자리 값으로 패딩한다(numpy 의 mode="edge" 와 같다).
                val idx = (i + k).coerceIn(0, src.size - 1)
                val stage = src[idx]
                if (stage in 0 until nClasses) counts[stage]++
            }
            var top = 0
            for (s in 1 until nClasses) if (counts[s] > counts[top]) top = s
            val own = src[i]
            if (own != top && own in 0 until nClasses && counts[own] == 1) {
                path[i] = top
            }
        }
    }

    /** 로그 공간 Viterbi. 초기 분포는 균등(= 학습 쪽 CRF 와 동일한 가정). */
    /**
     * Viterbi 를 끈 경로 — epoch 마다 독립적으로 최댓값을 고른다.
     * 파이썬 `decode_full` 의 `else: decoded = np.argmax(p, axis=-1)` 와 같다.
     * 전이 제약이 빠지지만 뒤의 최소지속·REM 잠복·다수결 단계가 그대로 돌아
     * 생리학적으로 불가능한 짧은 구간은 거기서 걸러진다.
     */
    private fun argmaxPath(probabilities: List<FloatArray>): IntArray =
        IntArray(probabilities.size) { t ->
            val row = probabilities[t]
            var best = 0
            for (s in 1 until row.size) if (row[s] > row[best]) best = s
            best
        }

    /** epoch별 클래스 확률과 단계 전이 확률로 가장 그럴듯한 단계 경로를 찾는다(로그 공간 Viterbi). */
    private fun viterbi(probabilities: List<FloatArray>): IntArray {
        val t = probabilities.size
        val delta = Array(t) { FloatArray(nClasses) }
        val psi = Array(t) { IntArray(nClasses) }

        val uniformLogPrior = safeLog(1f / nClasses)
        for (s in 0 until nClasses) {
            delta[0][s] = uniformLogPrior + safeLog(probabilities[0].getOrElse(s) { 0f })
        }

        for (i in 1 until t) {
            val emission = probabilities[i]
            for (s in 0 until nClasses) {
                var bestScore = Float.NEGATIVE_INFINITY
                var bestPrev = 0
                for (p in 0 until nClasses) {
                    val score = delta[i - 1][p] + logTransition[p][s]
                    if (score > bestScore) {
                        bestScore = score
                        bestPrev = p
                    }
                }
                delta[i][s] = bestScore + safeLog(emission.getOrElse(s) { 0f })
                psi[i][s] = bestPrev
            }
        }

        val path = IntArray(t)
        var best = 0
        for (s in 1 until nClasses) if (delta[t - 1][s] > delta[t - 1][best]) best = s
        path[t - 1] = best
        for (i in t - 2 downTo 0) path[i] = psi[i + 1][path[i + 1]]
        return path
    }

    /**
     * 최소 지속시간 규칙: [minRunEpochs]보다 짧은 구간은 이웃으로 흡수한다.
     *
     * 어느 이웃으로 흡수할지는 "더 긴 쪽"을 따른다 — 짧은 구간 양옆이 같은 단계면 그 단계로
     * 메워지고, 다르면 더 안정적인(긴) 쪽에 붙인다. 경계(첫/마지막 구간)는 유일한 이웃을 쓴다.
     * 구간을 합치면 이웃 구간이 더 길어져 다시 검사할 필요가 없으므로 한 번만 훑는다.
     */
    private fun applyMinimumRunLength(path: IntArray) {
        if (path.size < 2) return
        // ⚠️ 한 패스에 **짧은 구간 하나만** 고치고 구간을 다시 계산한다.
        // 파이썬(`postprocess.apply_minimum_run`)이 첫 구간을 처리한 뒤 break 하기
        // 때문인데, 이유가 있다 — 흡수하면 이웃 구간이 합쳐져 길이가 달라지므로
        // 낡은 구간 목록으로 계속 고치면 두 구현의 결과가 갈린다.
        // 상한 8 은 무한루프 방지용이다(실제로는 2~3회 안에 끝난다).
        for (guard in 0 until 8) {
            val runs = toRuns(path)
            var changed = false
            for (index in runs.indices) {
                val run = runs[index]
                val minLen = minRunEpochs.getOrElse(run.stage) { 1 }
                if (run.length >= minLen) continue

                val prev = runs.getOrNull(index - 1)
                val next = runs.getOrNull(index + 1)
                // 구간이 하나뿐이면 흡수시킬 이웃이 없다(파이썬은 여기서 건너뛴다).
                if (prev == null && next == null) continue
                // 더 긴 쪽 이웃에 흡수시킨다 — 짧은 쪽에 붙이면 그 이웃이 또 짧아진다.
                val target = if (next == null || (prev != null && prev.length >= next.length)) {
                    prev!!.stage
                } else {
                    next.stage
                }
                for (i in run.start until run.start + run.length) path[i] = target
                changed = true
                break
            }
            if (!changed) break
        }
    }

    /**
     * REM 잠복기 규칙: 수면 개시(첫 비-Wake epoch) 이후 [remLatencyEpochs] 이전에 나타난 REM 은
     * 얕은수면으로 바꾼다. 입면 직후 REM 은 정상 수면에서 사실상 나오지 않는다.
     */
    private fun applyRemLatency(path: IntArray) {
        var sleepOnset = -1
        for (i in path.indices) {
            if (path[i] != SleepStageTransitions.WAKE) {
                sleepOnset = i
                break
            }
        }
        if (sleepOnset < 0) return
        val limit = minOf(path.size, sleepOnset + remLatencyEpochs)
        for (i in sleepOnset until limit) {
            if (path[i] == SleepStageTransitions.REM) path[i] = SleepStageTransitions.LIGHT
        }
    }

    /** 같은 단계가 이어진 구간(단계, 시작 인덱스, 길이). */
    private class Run(val stage: Int, val start: Int, val length: Int)

    /** 단계 경로를 연속 구간 목록으로 묶는다. */
    private fun toRuns(path: IntArray): List<Run> {
        val runs = ArrayList<Run>()
        var start = 0
        for (i in 1..path.size) {
            if (i == path.size || path[i] != path[start]) {
                runs.add(Run(path[start], start, i - start))
                start = i
            }
        }
        return runs
    }

    private companion object {
        /** log(0) = -Inf 는 Viterbi 비교에서 NaN 을 만들 수 있어 바닥값으로 치환한다. */
        /**
         * 로그 확률의 바닥값. 파이썬은 `log(clip(p, 1e-12, 1.0))` 을 쓰므로
         * 같은 값인 `ln(1e-12) = -27.631021` 로 맞춘다. 예전 -30f 는 임의값이라
         * 확률이 아주 작은 구간에서 두 구현의 Viterbi 경로가 갈릴 수 있었다.
         */
        const val LOG_FLOOR = -27.631021f

        /** 0 이하 확률에서도 -무한대가 나오지 않게 바닥값을 둔 로그. */
        fun safeLog(v: Float): Float = if (v <= 0f) LOG_FLOOR else maxOf(ln(v), LOG_FLOOR)
    }
}
