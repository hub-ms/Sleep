package com.somniwave.app.data.local

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.somniwave.app.data.local.dao.SleepSessionDao
import com.somniwave.app.data.local.generated.SleepDatabase
import com.somniwave.app.domain.model.SignalSample
import com.somniwave.app.domain.model.SmartWakeResult
import com.somniwave.app.testing.TestModels
import com.somniwave.app.testing.inMemoryDatabase
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 12-08 세션 확장 컬럼(signalTimeline, smartWake)의 저장·읽기와 v1 → v2 마이그레이션. */
class NightSignalsStorageTest {

    private val signals = listOf(
        SignalSample(t = 60_000L, activity = 0.01f, lux = 0.5f),
        SignalSample(t = 120_000L, activity = null, lux = 42f),
    )
    private val smartWake = SmartWakeResult(
        firedAtMillis = 1_000_000L,
        targetMillis = 1_720_000L,
        stage = "N1",
        reasons = listOf(SmartWakeResult.REASON_MOVEMENT, SmartWakeResult.REASON_LIGHT),
    )

    @Test
    fun `신호와 스마트 알람 결과를 저장했다가 그대로 읽는다`() = runTest {
        val dao = SleepSessionDao(inMemoryDatabase())
        dao.insertSession(TestModels.session(sessionId = "n1").copy(signalTimeline = signals, smartWake = smartWake))

        val read = dao.getSessionById("n1")!!
        assertEquals(signals, read.signalTimeline)
        assertEquals(smartWake, read.smartWake)
        assertEquals(12, read.smartWake!!.minutesEarly)
    }

    @Test
    fun `값이 없는 세션은 null 로 읽는다`() = runTest {
        val dao = SleepSessionDao(inMemoryDatabase())
        dao.insertSession(TestModels.session(sessionId = "n2"))

        val read = dao.getSessionById("n2")!!
        assertNull(read.signalTimeline)
        assertNull(read.smartWake)
    }

    @Test
    fun `v1 DB 를 v2 로 올리면 기존 행은 null 로 읽히고 새 값도 저장된다`() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        // 12-08 이전(v1) 스키마의 세션 테이블.
        driver.execute(
            null,
            """
            CREATE TABLE SleepSessionEntity (
                sessionId TEXT NOT NULL PRIMARY KEY,
                date TEXT NOT NULL,
                wakeTime TEXT NOT NULL,
                environmentHistory TEXT NOT NULL,
                environmentStats TEXT NOT NULL,
                environmentFlags TEXT NOT NULL,
                awakeMinutes REAL NOT NULL,
                lightMinutes REAL NOT NULL,
                deepMinutes REAL NOT NULL,
                remMinutes REAL NOT NULL,
                targetMinutes REAL NOT NULL,
                sleepLatencyMinutes REAL NOT NULL,
                stageTimeline TEXT NOT NULL,
                stagesDistribution TEXT NOT NULL,
                wakeCount INTEGER NOT NULL,
                sleepEfficiency INTEGER NOT NULL,
                createdAt INTEGER NOT NULL,
                playedMusicName TEXT
            )
            """.trimIndent(),
            0,
        )
        driver.execute(
            null,
            """
            INSERT INTO SleepSessionEntity VALUES (
                'old', '2026-11-20', '2026-11-21T07:00', '[]', '{"noise":{"avg":30.0,"max":40.0}}', '{"isNoiseDanger":false}',
                10.0, 200.0, 60.0, 60.0, 480.0, 12.0, '', '', 1, 90, 1, NULL
            )
            """.trimIndent(),
            0,
        )

        assertEquals(2L, SleepDatabase.Schema.version)
        SleepDatabase.Schema.migrate(driver, 1, SleepDatabase.Schema.version)

        val dao = SleepSessionDao(SleepDatabaseFactory.create(driver))
        val old = dao.getSessionById("old")!!
        assertNull(old.signalTimeline)
        assertNull(old.smartWake)

        dao.insertSession(TestModels.session(sessionId = "new").copy(signalTimeline = signals, smartWake = smartWake))
        assertEquals(smartWake, dao.getSessionById("new")!!.smartWake)
    }
}
