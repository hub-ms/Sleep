package com.soundsleeper.app.platform

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.soundsleeper.app.data.local.generated.SleepDatabase

/** `sleep_database.db` 파일을 여는 Android SQLite 드라이버 생성기. 스키마 버전이 오르면 .sqm 마이그레이션을 돌린다. */
actual class DatabaseDriverFactory(private val context: Context) {
    /** DB 드라이버를 연다. */
    actual fun createDriver(): SqlDriver {
        return AndroidSqliteDriver(SleepDatabase.Schema, context, "sleep_database.db")
    }
}