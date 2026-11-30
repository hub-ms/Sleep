package com.soundsleeper.app.domain.repository

import com.soundsleeper.app.domain.model.Alarm
import com.soundsleeper.app.domain.model.SleepSetting
import kotlinx.coroutines.flow.Flow

/** 기상 알람·취침 알림 설정 저장소(로컬 DB의 단일 행). */
interface SleepSettingRepository {
    /** 알람 설정 전체를 저장한다. */
    suspend fun upsertAlarm(alarm: Alarm)
    /** 기상 알람 시각을 바꾼다. */
    suspend fun updateAlarmTime(hour: Int, minute: Int)
    /** 기상 알람을 켜거나 끈다. */
    suspend fun updateAlarmEnabled(isEnabled: Boolean)
    /** 스마트 알람(얕은 잠일 때 미리 깨우기)을 켜거나 끈다. */
    suspend fun updateSmartAlarmEnabled(isEnabled: Boolean)
    /** 스마트 알람이 알람 시각보다 얼마나(분) 먼저 깨울 수 있는지. */
    suspend fun updateSmartAlarmRange(range: Int)
    /** 알람 소리를 바꾼다. */
    suspend fun updateSound(sound: Alarm.Sound)
    /** 알람·알림 설정의 변화를 흘려보낸다. */
    fun observeSettings(): Flow<SleepSetting>
    /** 취침 알림 시각을 바꾼다. */
    suspend fun updateReminderTime(hour: Int, minute: Int)

    /** 취침 알림을 켜거나 끈다. */
    suspend fun updateReminderEnabled(isEnabled: Boolean)
}