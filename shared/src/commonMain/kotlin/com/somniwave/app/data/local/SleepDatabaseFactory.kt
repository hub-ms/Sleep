package com.somniwave.app.data.local

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.db.SqlDriver
import com.somniwave.app.data.local.generated.SleepDatabase
import com.somniwave.app.domain.model.Alarm
import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.domain.model.SignalSample
import com.somniwave.app.domain.model.SleepStage
import com.somniwave.app.domain.model.SmartWakeResult
import kotlinx.serialization.builtins.ListSerializer
import com.somniwave.app.enum_.MusicCategory
import com.somniwave.app.enum_.SleepStageType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/**
 * SQLDelight [SleepDatabase]를 컬럼 어댑터와 함께 만든다.
 *
 * 어댑터는 플랫폼과 무관한 순수 변환(문자열·JSON ↔ 도메인 타입)이라 commonMain에 둔다.
 * 앱(androidMain의 DatabaseHolder)은 Android 드라이버로, 단위 테스트는 JVM 인메모리 SQLite
 * 드라이버로 같은 함수를 불러 실제와 똑같은 직렬화 규칙을 쓴다.
 */
object SleepDatabaseFactory {

    /** DB 컬럼에 JSON으로 저장하는 값들의 직렬화 설정. 필드가 늘거나 줄어도 옛 행을 읽을 수 있게 관대하게 둔다. */
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        isLenient = true
    }

    /** [driver] 위에 어댑터를 모두 연결한 DB를 만든다. 스키마 생성·마이그레이션은 드라이버 쪽 책임이다. */
    fun create(driver: SqlDriver): SleepDatabase = SleepDatabase(
        driver = driver,
        SleepSettingEntityAdapter = SleepSettingEntity.Adapter(
            alarmHourAdapter = intAdapter,
            alarmMinuteAdapter = intAdapter,
            reminderHourAdapter = intAdapter,
            reminderMinuteAdapter = intAdapter,
            smartAlarmRangeAdapter = intAdapter,
            soundAdapter = jsonAdapter(Alarm.Sound.serializer()),
        ),
        SleepMusicEntityAdapter = SleepMusicEntity.Adapter(
            volumeAdapter = floatAdapter,
            categoryAdapter = jsonAdapter(serializer<MusicCategory>()),
        ),
        SleepSessionEntityAdapter = SleepSessionEntity.Adapter(
            dateAdapter = localDateAdapter,
            wakeTimeAdapter = localDateTimeAdapter,
            stageTimelineAdapter = sleepStageListAdapter,
            stagesDistributionAdapter = sleepStageTypeMapAdapter,
            wakeCountAdapter = intAdapter,
            sleepEfficiencyAdapter = intAdapter,
            environmentHistoryAdapter = environmentHistoryAdapter,
            environmentFlagsAdapter = jsonAdapter(EnvironmentFeature.Flag.serializer()),
            environmentStatsAdapter = jsonAdapter(EnvironmentFeature.Statistics.serializer()),
            signalTimelineAdapter = jsonAdapter(ListSerializer(SignalSample.serializer())),
            smartWakeAdapter = jsonAdapter(SmartWakeResult.serializer()),
        ),
        UserEntityAdapter = UserEntity.Adapter(
            createdAtAdapter = localDateTimeAdapter,
            updatedAtAdapter = localDateTimeAdapter,
            lastLoginAtAdapter = localDateTimeAdapter,
        ),
    )

    // ── 기본 타입 ──────────────────────────────────────────────

    /** SQLite INTEGER(Long) ↔ Int. */
    private val intAdapter = object : ColumnAdapter<Int, Long> {
        override fun decode(databaseValue: Long) = databaseValue.toInt()
        override fun encode(value: Int) = value.toLong()
    }

    /** SQLite REAL(Double) ↔ Float. */
    private val floatAdapter = object : ColumnAdapter<Float, Double> {
        override fun decode(databaseValue: Double) = databaseValue.toFloat()
        override fun encode(value: Float) = value.toDouble()
    }

    /** ISO-8601 문자열 ↔ LocalDateTime. */
    private val localDateTimeAdapter = object : ColumnAdapter<LocalDateTime, String> {
        override fun decode(databaseValue: String): LocalDateTime = LocalDateTime.parse(databaseValue)
        override fun encode(value: LocalDateTime): String = value.toString()
    }

    /** "YYYY-MM-DD" ↔ LocalDate. */
    private val localDateAdapter = object : ColumnAdapter<LocalDate, String> {
        override fun decode(databaseValue: String): LocalDate = LocalDate.parse(databaseValue)
        override fun encode(value: LocalDate): String = value.toString()
    }

    // ── JSON 컬럼 ─────────────────────────────────────────────

    /** 직렬화 가능한 단일 객체를 JSON 문자열 컬럼으로 저장하는 범용 어댑터. */
    private fun <T : Any> jsonAdapter(serializer: KSerializer<T>) =
        object : ColumnAdapter<T, String> {
            override fun decode(databaseValue: String): T = json.decodeFromString(serializer, databaseValue)
            override fun encode(value: T): String = json.encodeToString(serializer, value)
        }

    /** 수면 단계 타임라인. 빈 문자열(초기 행)은 빈 목록으로 읽는다. */
    private val sleepStageListAdapter = object : ColumnAdapter<List<SleepStage>, String> {
        override fun decode(databaseValue: String): List<SleepStage> =
            if (databaseValue.isEmpty()) emptyList() else json.decodeFromString(databaseValue)
        override fun encode(value: List<SleepStage>): String = json.encodeToString(value)
    }

    /** 단계별 비율. enum 키를 이름 문자열로 바꿔 JSON 객체로 저장한다. */
    private val sleepStageTypeMapAdapter = object : ColumnAdapter<Map<SleepStageType, Float>, String> {
        override fun decode(databaseValue: String): Map<SleepStageType, Float> =
            if (databaseValue.isEmpty()) emptyMap()
            else json.decodeFromString<Map<String, Float>>(databaseValue).mapKeys { SleepStageType.valueOf(it.key) }
        override fun encode(value: Map<SleepStageType, Float>): String =
            json.encodeToString(value.entries.associate { it.key.name to it.value })
    }

    /** 밤사이 환경(소음 등) 스냅샷 목록. 빈 문자열은 빈 목록으로 읽는다. */
    private val environmentHistoryAdapter = object : ColumnAdapter<List<EnvironmentFeature.Snapshot>, String> {
        override fun decode(databaseValue: String): List<EnvironmentFeature.Snapshot> =
            if (databaseValue.isEmpty()) emptyList() else json.decodeFromString(databaseValue)
        override fun encode(value: List<EnvironmentFeature.Snapshot>): String = json.encodeToString(value)
    }
}
