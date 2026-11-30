package com.soundsleeper.app.data.sleep

import com.soundsleeper.app.domain.model.EnvironmentFeature
import com.soundsleeper.app.domain.model.SleepSession
import com.soundsleeper.app.domain.model.Stats
import com.soundsleeper.app.enum_.PredictionStageType
import com.soundsleeper.app.enum_.SleepStageType
import com.soundsleeper.app.testing.TestModels.analysis
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class SleepSessionFactoryTest {

    @Test
    fun `계산된 값을 그대로 담고 마지막 예측 시각을 기상 시각으로 쓴다`() {
        val last = 1_763_766_000_000L
        val duration = SleepSession.Duration(10.0, 200.0, 60.0, 50.0, 480.0, 15.0)
        val env = EnvironmentFeature(
            timestamp = 0L,
            snapshot = EnvironmentFeature.Snapshot(noise = 33f),
            stats = EnvironmentFeature.Statistics(noise = Stats(avg = 33f)),
            flag = EnvironmentFeature.Flag(isNoiseDanger = false),
        )

        val session = SleepSessionFactory().create(
            sessionId = "s-9",
            sessionDate = LocalDate(2026, 11, 21),
            analysisList = listOf(analysis(last - 30_000L, PredictionStageType.N2), analysis(last, PredictionStageType.AWAKE)),
            stageTimeline = emptyList(),
            stagesDistribution = mapOf(SleepStageType.LIGHT to 1f),
            duration = duration,
            sleepEfficiency = 91,
            wakeCount = 2,
            environmentFeatures = listOf(env, env),
            sessionNoiseStats = Stats(avg = 40f, max = 60f),
            sessionNoiseDanger = true,
            now = 123L,
            playedMusicName = "sleeper_train_cabin",
        )

        assertEquals("s-9", session.sessionId)
        assertEquals(Instant.fromEpochMilliseconds(last).toLocalDateTime(TimeZone.currentSystemDefault()), session.wakeTime)
        assertEquals(duration, session.duration)
        assertEquals(91, session.sleepEfficiency)
        assertEquals(2, session.wakeCount)
        assertEquals(listOf(33f, 33f), session.environment.history.map { it.noise })
        assertEquals(40f, session.environment.stats.noise.avg)
        assertEquals(true, session.environment.flags.isNoiseDanger)
        assertEquals(123L, session.createdAt)
        assertEquals("sleeper_train_cabin", session.playedMusicName)
    }
}
