package com.soundsleeper.app.platform

import app.cash.sqldelight.db.SqlDriver

/** 플랫폼별 SQLDelight 드라이버 생성기. Android는 파일 DB(스키마 마이그레이션 포함)를 연다. */
expect class DatabaseDriverFactory {
    /** DB 드라이버를 만든다. */
    fun createDriver(): SqlDriver
}