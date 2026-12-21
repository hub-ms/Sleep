package com.somniwave.app.util

import com.somniwave.app.enum_.PredictionStageType

/**
 * 사용자에게 **보여 주는** 수면 단계에만 거는 규칙. 모델과 [SleepHypnogramDecoder] 는 건드리지 않는다
 * (디코더는 `ml/script/postprocess.py` 와 파리티를 지켜야 하고, 보고 수치도 그 체인으로 나온다).
 *
 * 정상 수면 생리에 어긋나는 짧은 흐름만 고친다. 기준은 입면(첫 비-각성 epoch) 뒤 경과 시간이다.
 * 1. 첫 REM 은 보통 입면 후 70~110분 — [EARLY_REM_EPOCHS](45분) 안의 REM 은 얕은 잠으로.
 * 2. 깊은 잠은 얕은 잠을 거쳐 들어간다 — [EARLY_DEEP_EPOCHS](10분) 안의 깊은 잠은 얕은 잠으로.
 * 3. 깊은 잠은 밤 전반부에 몰린다 — [LATE_DEEP_START_EPOCHS](5시간) 뒤에는 [LATE_DEEP_MIN_EPOCHS](10분) 넘게
 *    이어진 깊은 잠만 남기고 짧은 조각은 얕은 잠으로.
 * 4. 자는 중 30초 한 칸짜리 각성은 측정 잡음일 때가 많다 — 앞 단계로 이어 붙인다(1분 이상 각성은 그대로).
 * 5. (12-10) REM 은 한 번 오면 보통 수 분 이상 이어진다 — [MIN_REM_EPOCHS](1분 30초)보다 짧은 REM 조각은 얕은 잠으로.
 *    4번 뒤에 돌려, 30초 각성으로 끊긴 REM 은 하나로 이어진 뒤 길이를 잰다.
 * 6. (12-10) 깊은 잠은 지속되는 덩어리로 나타난다 — 앞뒤가 깊은 잠이 아닌 30초 한 칸짜리 깊은 잠은 얕은 잠으로.
 *
 * 스마트 알람·음악 자동 정지는 원래 단계를 그대로 쓴다.
 */
object DisplayStageRules {
    /** 수면 개시 후 REM 을 보여 주지 않는 구간 — 90 epoch = 45분. */
    const val EARLY_REM_EPOCHS = 90

    /** 수면 개시 후 깊은 잠을 보여 주지 않는 구간 — 20 epoch = 10분. */
    const val EARLY_DEEP_EPOCHS = 20

    /** 이 시점(입면 후 600 epoch = 5시간) 뒤의 깊은 잠은 충분히 길 때만 보여 준다. */
    const val LATE_DEEP_START_EPOCHS = 600

    /** 늦은 깊은 잠으로 인정하는 최소 길이 — 20 epoch = 10분. */
    const val LATE_DEEP_MIN_EPOCHS = 20

    /** 이보다 짧은 REM 조각은 얕은 잠으로 보여 준다 — 3 epoch = 1분 30초. */
    const val MIN_REM_EPOCHS = 3

    /** 측정 중 화면이 새 단계로 바뀌려면 그 단계가 이어져야 하는 epoch 수 — 2 = 1분. */
    const val LIVE_HOLD_EPOCHS = 2

    /** 첫 비-각성 epoch. 없으면 -1. */
    fun sleepOnsetIndex(stages: List<PredictionStageType>): Int =
        stages.indexOfFirst { it != PredictionStageType.AWAKE }

    /** 밤 전체(리포트 저장용)에 규칙 1~6을 건다. 길이는 그대로고, 바뀐 것이 없으면 원본을 그대로 돌려준다. */
    fun applyToNight(stages: List<PredictionStageType>): List<PredictionStageType> {
        val onset = sleepOnsetIndex(stages)
        if (onset < 0) return stages
        val out = stages.toMutableList()
        var changed = false
        fun set(i: Int, stage: PredictionStageType) {
            if (out[i] != stage) {
                out[i] = stage
                changed = true
            }
        }

        // 1·2. 입면 직후 REM·깊은 잠 → 얕은 잠.
        for (i in onset until out.size) {
            val sinceOnset = i - onset
            if (out[i] == PredictionStageType.REM && sinceOnset < EARLY_REM_EPOCHS) set(i, PredictionStageType.N1)
            if (out[i] == PredictionStageType.N3 && sinceOnset < EARLY_DEEP_EPOCHS) set(i, PredictionStageType.N1)
        }

        // 3. 늦은 밤의 짧은 깊은 잠 조각 → 얕은 잠.
        var i = onset + LATE_DEEP_START_EPOCHS
        while (i < out.size) {
            if (out[i] != PredictionStageType.N3) { i++; continue }
            var end = i
            while (end < out.size && out[end] == PredictionStageType.N3) end++
            if (end - i < LATE_DEEP_MIN_EPOCHS) for (k in i until end) set(k, PredictionStageType.N1)
            i = end
        }

        // 4. 자는 중 한 칸짜리 각성 → 앞 단계로(뒤도 잠이어야 한다. 밤 끝의 각성은 기상이다).
        for (k in onset + 1 until out.size - 1) {
            if (out[k] == PredictionStageType.AWAKE &&
                out[k - 1] != PredictionStageType.AWAKE &&
                out[k + 1] != PredictionStageType.AWAKE
            ) {
                set(k, out[k - 1])
            }
        }

        // 5. 짧은 REM 조각 → 얕은 잠.
        var r = onset
        while (r < out.size) {
            if (out[r] != PredictionStageType.REM) { r++; continue }
            var end = r
            while (end < out.size && out[end] == PredictionStageType.REM) end++
            if (end - r < MIN_REM_EPOCHS) for (k in r until end) set(k, PredictionStageType.N1)
            r = end
        }

        // 6. 한 칸짜리 깊은 잠 섬 → 얕은 잠.
        for (k in onset until out.size) {
            if (out[k] != PredictionStageType.N3) continue
            val prevDeep = k > 0 && out[k - 1] == PredictionStageType.N3
            val nextDeep = k + 1 < out.size && out[k + 1] == PredictionStageType.N3
            if (!prevDeep && !nextDeep) set(k, PredictionStageType.N1)
        }
        return if (changed) out else stages
    }
}

/**
 * 측정 중 화면에 보여 줄 현재 단계. 실시간 디코딩의 마지막 epoch 는 뒤따르는 맥락이 없어 30초마다 튈 수 있으므로,
 * 새 단계가 [holdEpochs] 번 연속 나와야 표시를 바꾼다(한 칸짜리 각성도 여기서 걸러진다). 입면 직후 REM·깊은 잠과
 * 늦은 밤의 짧은 깊은 잠은 [DisplayStageRules.applyToNight] 와 같은 기준으로 다뤄, 측정 중 화면과 리포트가 어긋나지 않게 한다.
 *
 * 스마트 알람·음악 자동 정지는 원래 단계를 그대로 쓴다 — 이 클래스는 표시 전용이다.
 */
class LiveStageStabilizer(
    private val holdEpochs: Int = DisplayStageRules.LIVE_HOLD_EPOCHS,
    private val earlyRemEpochs: Int = DisplayStageRules.EARLY_REM_EPOCHS,
) {
    private var displayed = PredictionStageType.AWAKE
    private var candidate: PredictionStageType? = null
    private var candidateCount = 0
    private var epoch = 0
    private var onsetEpoch = -1

    fun next(raw: PredictionStageType): PredictionStageType {
        if (onsetEpoch < 0 && raw != PredictionStageType.AWAKE) onsetEpoch = epoch
        val sinceOnset = if (onsetEpoch >= 0) epoch - onsetEpoch else -1
        val stage = when {
            raw == PredictionStageType.REM && sinceOnset in 0 until earlyRemEpochs -> PredictionStageType.N1
            raw == PredictionStageType.N3 && sinceOnset in 0 until DisplayStageRules.EARLY_DEEP_EPOCHS -> PredictionStageType.N1
            else -> raw
        }
        epoch++
        // 늦은 밤 깊은 잠은 10분 이어져야 보여 준다(그 전까지는 지금 표시를 유지).
        val requiredHold = if (stage == PredictionStageType.N3 && sinceOnset >= DisplayStageRules.LATE_DEEP_START_EPOCHS) {
            DisplayStageRules.LATE_DEEP_MIN_EPOCHS
        } else {
            holdEpochs
        }
        if (stage == displayed) {
            candidate = null
            candidateCount = 0
            return displayed
        }
        if (stage == candidate) candidateCount++ else {
            candidate = stage
            candidateCount = 1
        }
        if (candidateCount >= requiredHold) {
            displayed = stage
            candidate = null
            candidateCount = 0
        }
        return displayed
    }

    fun reset() {
        displayed = PredictionStageType.AWAKE
        candidate = null
        candidateCount = 0
        epoch = 0
        onsetEpoch = -1
    }
}
