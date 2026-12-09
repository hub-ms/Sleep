package com.somniwave.app.enum_

/** 측정·알람에 필요한 권한 종류. */
enum class PermissionType {
    AUDIO,
    NOTIFICATION,
    /** 기상 알람을 OS AlarmManager로 정확히 예약하기 위한 권한(Android 12+). */
    EXACT_ALARM,
}
