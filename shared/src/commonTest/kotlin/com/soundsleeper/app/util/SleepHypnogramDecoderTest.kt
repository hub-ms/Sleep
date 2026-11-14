package com.soundsleeper.app.util

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [SleepHypnogramDecoder]가 거는 생리학적 제약을 고정한다.
 *
 * 이 디코더가 하는 일은 "모델이 epoch 마다 흔들려도 사람이 실제로 잘 수 있는 순서로만
 * 히프노그램을 만든다"는 것이라, 테스트도 전부 그 관점에서 쓴다.
 */
class SleepHypnogramDecoderTest {

    private val W = SleepStageTransitions.WAKE
    private val L = SleepStageTransitions.LIGHT
    private val D = SleepStageTransitions.DEEP
    private val R = SleepStageTransitions.REM

    /** 해당 클래스를 `p` 확률로 확신하고 나머지는 균등하게 나눠 가진 분포. */
    private fun peak(stage: Int, p: Float = 0.9f): FloatArray {
        val rest = (1f - p) / 3f
        return FloatArray(4) { if (it == stage) p else rest }
    }

    private fun seq(vararg stages: Int): List<FloatArray> = stages.map { peak(it) }

    @Test
    fun `확신이 뚜렷하면 입력 단계를 그대로 돌려준다`() {
        // 각 구간을 최소 지속시간(Deep/REM 3 epoch)보다 길게 둬서 규칙이 건드리지 않게 한다.
        val stages = IntArray(30) { W } + IntArray(30) { L } + IntArray(30) { D }
        val decoded = SleepHypnogramDecoder().decode(stages.map { peak(it) })
        assertContentEquals(stages, decoded)
    }

    @Test
    fun `Deep에서 REM으로 직접 넘어가지 않는다`() {
        // 모델이 Deep 30개 뒤에 곧바로 REM 30개를 강하게 주장해도,
        // Deep->REM 전이확률이 0이므로 경로가 그대로 이어질 수 없다.
        val input = seq(*(IntArray(30) { D } + IntArray(30) { R }))
        val decoded = SleepHypnogramDecoder().decode(input)

        for (i in 1 until decoded.size) {
            val from = decoded[i - 1]
            val to = decoded[i]
            assertTrue(
                !(from == D && to == R) && !(from == R && to == D),
                "생리학적으로 불가능한 전이가 남아 있다: index=$i ${from}->${to}"
            )
        }
    }

    @Test
    fun `한 epoch짜리 Deep 스파이크는 주변으로 흡수된다`() {
        // 얕은수면 한가운데 Deep 이 30초만 튀는 건 사실상 전부 분류 잡음이다.
        val stages = IntArray(61) { L }.also { it[30] = D }
        val decoded = SleepHypnogramDecoder().decode(stages.map { peak(it) })

        assertEquals(L, decoded[30], "1 epoch 짜리 Deep 스파이크가 남아 있다")
        assertTrue(decoded.none { it == D }, "Deep 구간이 전부 사라져야 한다")
    }

    @Test
    fun `입면 직후 REM은 얕은수면으로 바뀐다`() {
        // Wake 5 → REM 10 → Light 40. REM 잠복기(20 epoch = 10분) 안쪽이라 허용되지 않는다.
        val stages = IntArray(5) { W } + IntArray(10) { R } + IntArray(40) { L }
        val decoded = SleepHypnogramDecoder().decode(stages.map { peak(it) })

        val onset = decoded.indexOfFirst { it != W }
        assertTrue(onset >= 0, "수면 개시 지점을 찾지 못했다")
        val latencyWindow = decoded.slice(
            onset until minOf(decoded.size, onset + SleepStageTransitions.REM_LATENCY_EPOCHS)
        )
        assertTrue(
            latencyWindow.none { it == R },
            "수면 개시 후 ${SleepStageTransitions.REM_LATENCY_EPOCHS} epoch 안에 REM 이 남아 있다: $latencyWindow"
        )
    }

    @Test
    fun `충분히 늦게 나온 REM은 그대로 유지된다`() {
        // Wake 5 → Light 40(=20분, 잠복기 10분을 충분히 넘김) → REM 20.
        val stages = IntArray(5) { W } + IntArray(40) { L } + IntArray(20) { R }
        val decoded = SleepHypnogramDecoder().decode(stages.map { peak(it) })

        assertTrue(decoded.takeLast(20).all { it == R }, "정상 잠복기 뒤의 REM 까지 지워졌다")
    }

    @Test
    fun `빈 입력은 빈 결과를 돌려준다`() {
        assertContentEquals(IntArray(0), SleepHypnogramDecoder().decode(emptyList()))
        assertEquals(W, SleepHypnogramDecoder().decodeLatest(emptyList()))
    }

    @Test
    fun `decodeLatest는 decode 결과의 마지막 epoch와 같다`() {
        val stages = IntArray(5) { W } + IntArray(40) { L } + IntArray(20) { R }
        val probabilities = stages.map { peak(it) }
        val decoder = SleepHypnogramDecoder()

        assertEquals(decoder.decode(probabilities).last(), decoder.decodeLatest(probabilities))
    }

    @Test
    fun `전이행렬 마스킹은 각 행을 확률분포로 되돌린다`() {
        val masked = SleepStageTransitions.maskImpossible(SleepStageTransitions.DEFAULT_MATRIX)
        assertEquals(0f, masked[D][R], "Deep->REM 이 0 이 아니다")
        assertEquals(0f, masked[R][D], "REM->Deep 이 0 이 아니다")
        for ((i, row) in masked.withIndex()) {
            assertTrue(kotlin.math.abs(row.sum() - 1f) < 1e-5f, "행 $i 의 합이 1이 아니다: ${row.sum()}")
        }
    }

    @Test
    fun `마스킹은 원본 행렬을 건드리지 않는다`() {
        val before = SleepStageTransitions.DEFAULT_MATRIX[L].copyOf()
        SleepStageTransitions.maskImpossible(SleepStageTransitions.DEFAULT_MATRIX)
        assertContentEquals(before, SleepStageTransitions.DEFAULT_MATRIX[L])
    }

    // ========================================================================
    // 파이썬 파리티 — 이 테스트가 이 파일에서 가장 중요하다
    // ========================================================================

    /**
     * 기기 디코더가 `ml/script/postprocess.py` 의 `decode_full` 과 **같은 경로**를 내야 한다.
     *
     * 왜 필요한가: 두 구현은 다른 언어·다른 파일이라 조용히 갈라진다. 실제로 갈라져 있었다 —
     * 기기 쪽에 클래스 바이어스·시간 prior·다수결 롤백이 통째로 빠져 있었고, 그건 시간
     * prior 0 설정과 같아 실측상 가장 나쁜 조합이었다(fold 0: macro F1 0.3456 / REM F1 0.000,
     * 보고 수치는 0.4704 / 0.350). 아무도 몰랐던 이유는 대조할 장치가 없었기 때문이다.
     *
     * fixture 는 `python ml/script/preprocess.py export-fixture` 가 만든다.
     * **디코더를 fixture 의 상수로 구성한다** — 기본값으로 만들면 한쪽 기본값이 바뀌었을 때
     * 무엇이 틀렸는지 알 수 없다.
     */
    @Test
    fun `디코딩 결과가 파이썬 decode_full 과 완전히 같다`() {
        val decoder = SleepHypnogramDecoder(
            transitionMatrix = ParityFixture.DECODE_TRANSITION,
            timePrior = ParityFixture.DECODE_TIME_PRIOR,
            timePriorStrength = ParityFixture.DECODE_TIME_PRIOR_STRENGTH,
            classBias = ParityFixture.DECODE_CLASS_BIAS,
            decodeTemperature = ParityFixture.DECODE_TEMPERATURE,
            useViterbi = ParityFixture.DECODE_USE_VITERBI,
        )
        val actual = decoder.decode(
            ParityFixture.DECODE_PROBS.toList(),
            ParityFixture.DECODE_TIME_FEATURES.toList(),
        )

        val expected = ParityFixture.DECODE_EXPECTED
        assertEquals(expected.size, actual.size, "에포크 수가 다르다")
        val mismatches = expected.indices.filter { expected[it] != actual[it] }
        assertTrue(
            mismatches.isEmpty(),
            "파이썬과 다른 에포크 " + mismatches.size + "개: " +
                mismatches.take(10).joinToString { "i=" + it + " py=" + expected[it] + " kt=" + actual[it] },
        )
    }

    /**
     * 시간 prior 를 끄면(= 예전 기기 동작) 결과가 **달라져야** 한다.
     * 같다면 시간 prior 가 사실상 적용되지 않고 있다는 뜻이라, 위 파리티 테스트가
     * 통과해도 의미가 없다.
     */
    @Test
    fun `시간 prior 가 실제로 경로를 바꾼다`() {
        val withPrior = SleepHypnogramDecoder(
            transitionMatrix = ParityFixture.DECODE_TRANSITION,
            timePrior = ParityFixture.DECODE_TIME_PRIOR,
            timePriorStrength = ParityFixture.DECODE_TIME_PRIOR_STRENGTH,
            classBias = ParityFixture.DECODE_CLASS_BIAS,
            decodeTemperature = ParityFixture.DECODE_TEMPERATURE,
            useViterbi = ParityFixture.DECODE_USE_VITERBI,
        ).decode(ParityFixture.DECODE_PROBS.toList(), ParityFixture.DECODE_TIME_FEATURES.toList())

        val withoutPrior = SleepHypnogramDecoder(
            transitionMatrix = ParityFixture.DECODE_TRANSITION,
            timePrior = null,
            classBias = ParityFixture.DECODE_CLASS_BIAS,
            decodeTemperature = ParityFixture.DECODE_TEMPERATURE,
            useViterbi = ParityFixture.DECODE_USE_VITERBI,
        ).decode(ParityFixture.DECODE_PROBS.toList(), ParityFixture.DECODE_TIME_FEATURES.toList())

        assertTrue(
            !withPrior.contentEquals(withoutPrior),
            "시간 prior 를 꺼도 결과가 같다 — prior 가 적용되지 않고 있다",
        )
    }

    /**
     * Viterbi 스위치가 실제로 경로를 바꾼다.
     *
     * 왜 테스트하나: 배포 기본값은 `USE_VITERBI = false` 인데 fixture 는 켠 쪽을 대조한다.
     * 스위치가 배선되지 않았다면 두 설정이 같은 결과를 내고, 그러면 위 파리티 테스트가
     * 통과해도 **배포 경로는 검증되지 않은 채**로 남는다.
     * 파이썬 실측: 같은 fixture 에서 켜고 끈 경로가 **48 에포크 중 5개** 다르다.
     */
    @Test
    fun `Viterbi 를 끄면 경로가 달라진다`() {
        fun run(useViterbi: Boolean) = SleepHypnogramDecoder(
            transitionMatrix = ParityFixture.DECODE_TRANSITION,
            timePrior = ParityFixture.DECODE_TIME_PRIOR,
            timePriorStrength = ParityFixture.DECODE_TIME_PRIOR_STRENGTH,
            classBias = ParityFixture.DECODE_CLASS_BIAS,
            decodeTemperature = ParityFixture.DECODE_TEMPERATURE,
            useViterbi = useViterbi,
        ).decode(ParityFixture.DECODE_PROBS.toList(), ParityFixture.DECODE_TIME_FEATURES.toList())

        val on = run(true)
        val off = run(false)
        assertEquals(on.size, off.size, "에포크 수가 달라졌다")
        assertTrue(
            !on.contentEquals(off),
            "Viterbi 를 꺼도 결과가 같다 — useViterbi 가 배선되지 않았다",
        )
        // Viterbi 를 끄면 **전이 제약이 빠진다** — Deep<->REM 직접 전이를 막는 것은
        // 전이행렬이고, 그 행렬은 Viterbi 안에서만 쓰인다. 그래서 그건 단정하지 않는다.
        // 대신 Viterbi 와 무관하게 늘 도는 **최소 지속 규칙**은 지켜져야 한다.
        var i = 0
        while (i < off.size) {
            var j = i
            while (j < off.size && off[j] == off[i]) j++
            val stage = off[i]
            val minRun = SleepStageTransitions.MIN_RUN_EPOCHS[stage]
            // 배열의 양 끝 구간은 잘려 있을 수 있으므로 내부 구간만 본다.
            if (i > 0 && j < off.size) {
                assertTrue(
                    j - i >= minRun,
                    "Viterbi 를 끈 경로에 최소 지속(" + minRun + ")보다 짧은 " +
                        stage + " 구간이 남아 있다: " + i + ".." + (j - 1),
                )
            }
            i = j
        }
    }

    /** 확률 리스트는 디코딩 중에 변형되면 안 된다(호출부가 같은 버퍼를 계속 쓴다). */
    @Test
    fun `디코딩이 입력 확률을 건드리지 않는다`() {
        val probs = ParityFixture.DECODE_PROBS.map { it.copyOf() }
        val snapshot = probs.map { it.copyOf() }
        SleepHypnogramDecoder().decode(probs, ParityFixture.DECODE_TIME_FEATURES.toList())
        for (i in probs.indices) assertContentEquals(snapshot[i], probs[i], "에포크 " + i + " 확률이 변형됐다")
    }
}
