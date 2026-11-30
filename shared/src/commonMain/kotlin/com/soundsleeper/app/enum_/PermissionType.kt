package com.soundsleeper.app.enum_

/** 측정·알람에 필요한 권한 종류. */
enum class PermissionType {
    AUDIO,
    NOTIFICATION,
    BATTERY_OPTIMIZATION,
    /** 기상 알람을 OS AlarmManager로 정확히 예약하기 위한 권한(Android 12+). */
    EXACT_ALARM,
    /** 백업 알람이 잠금화면 위에 전체화면으로 뜰 수 있는지(Android 14+). */
    FULL_SCREEN_INTENT,
}