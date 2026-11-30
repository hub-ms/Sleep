package com.soundsleeper.app.data.sleep

import com.soundsleeper.app.enum_.PredictionStageType
import com.soundsleeper.app.enum_.SleepStageType
import com.soundsleeper.app.testing.TestModels.analysis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class SleepStageTimelineGeneratorTest {

    private val generator = SleepStageTimelineGenerator()
    private val t0 = 1_763_740_800_000L // 임의의 기준 시각
    private val window = 30_000L

    @Test
    fun `빈 입력은 빈 타임라인`() {
        assertTrue(generator.generate(emptyList(), "s").isEmpty())
    }

    @Test
    fun `연속된 같은 단계는 한 구간으로 합치고 N1 N2는 LIGHT N3는 DEEP으로 묶는다`() {
        val list = listOf(
            analysis(t0, PredictionStageType.AWAKE),
            analysis(t0 + window, PredictionStageType.N1),
            analysis(t0 + 2 * window, PredictionStageType.N2),
            analysis(t0 + 3 * window, PredictionStageType.N3),
            analysis(t0 + 4 * window, PredictionStageType.N3),
            analysis(t0 + 5 * window, PredictionStageType.REM),
        )

        val timeline = generator.generate(list, "s")

        assertEquals(
            listOf(SleepStageType.AWAKE, SleepStageType.LIGHT, SleepStageType.DEEP, SleepStageType.REM),
            timeline.map { it.type },
        )
        assertEquals(listOf(30.seconds, 1.minutes, 1.minutes, 30.seconds), timeline.map { it.duration })
        assertTrue(timeline.all { it.sessionId == "s" })
    }

    @Test
    fun `윈도우 길이가 있으면 그 값을, 없으면 다음 샘플까지의 간격을 구간 길이로 쓴다`() {
        val list = listOf(
            analysis(t0, PredictionStageType.N2, windowMs = 45_000L),
            analysis(t0 + 45_000L, PredictionStageType.N2),               // 다음까지 20초
            analysis(t0 + 65_000L, PredictionStageType.N2),               // 마지막: 기본 30초
        )

        val timeline = generator.generate(list, "s")

        assertEquals(1, timeline.size)
        assertEquals((45 + 20 + 30).seconds, timeline.single().duration)
    }

    @Test
    fun `5분을 넘는 공백은 실제 간격 대신 기본 30초로 계산한다`() {
        val list = listOf(
            analysis(t0, PredictionStageType.REM),
            analysis(t0 + 10.minutes.inWholeMilliseconds, PredictionStageType.REM),
        )

        assertEquals(1.minutes, generator.generate(list, "s").single().duration)
    }
}
