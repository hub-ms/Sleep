package com.soundsleeper.app.data.local.mapper

import com.soundsleeper.app.data.local.SleepSettingEntity
import com.soundsleeper.app.domain.model.Alarm
import com.soundsleeper.app.domain.model.Reminder
import com.soundsleeper.app.domain.model.SleepSetting

/** 설정 행을 알람·취침 알림 설정으로 나눠 바꾼다. */
fun SleepSettingEntity.toDomain() = SleepSetting(
    alarm = Alarm(
        hour = alarmHour,
        minute = alarmMinute,
        isEnabled = isAlarmEnabled,
        isSmartAlarmEnabled = isSmartAlarmEnabled,
        smartAlarmRange = if (isSmartAlarmEnabled) smartAlarmRange else 0,
        sound = sound,
    ),
    reminder = Reminder(
        hour = reminderHour,
        minute = reminderMinute,
        isEnabled = isReminderEnabled
    )
)
