package com.soundsleeper.app.platform

import app.cash.sqldelight.db.SqlDriver

/** JVM(데스크톱·테스트)용 자리표시자. 테스트는 이 대신 인메모리 JDBC 드라이버를 직접 만든다. */
actual class DatabaseDriverFactory {
    /** JVM에서는 앱 DB를 열지 않는다(호출되면 예외). */
    actual fun createDriver(): SqlDriver {
        return TODO("JVM에서는 앱 DB 드라이버를 제공하지 않는다 — 테스트는 JdbcSqliteDriver 인메모리 DB를 직접 만든다")
    }
}