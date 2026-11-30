package com.soundsleeper.app.data.local.repository

import com.russhwolf.settings.ExperimentalSettingsApi
import com.soundsleeper.app.data.local.dao.SleepSettingDao
import com.soundsleeper.app.data.local.mapper.toDomain
import com.soundsleeper.app.domain.model.Alarm
import com.soundsleeper.app.domain.model.Reminder
import com.soundsleeper.app.domain.model.SleepSetting
import com.soundsleeper.app.domain.repository.SleepSettingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [SleepSettingRepository] 구현(로컬 DB). */
@ExperimentalSettingsApi
class SleepSettingRepositoryImpl(
    private val sleepSettingDao: SleepSettingDao,
) : SleepSettingRepository {
    override suspend fun upsertAlarm(alarm: Alarm) = sleepSettingDao.upsertAlarm(
        hour = alarm.hour,
        minute = alarm.minute,
        isEnabled = alarm.isEnabled,
        isSmartAlarmEnabled = alarm.isSmartAlarmEnabled, smartAlarmRange = alarm.smartAlarmRange,
        sound = alarm.sound
    )
    override suspend fun updateAlarmTime(hour: Int, minute: Int) {
        sleepSettingDao.updateAlarmTime(hour = hour, minute = minute)
    }
    override suspend fun updateAlarmEnabled(isEnabled: Boolean) {
        sleepSettingDao.updateEnabled(isEnabled)
    }
    override suspend fun updateSmartAlarmEnabled(isEnabled: Boolean) {
        sleepSettingDao.updateSmartAlarmEnabled(isEnabled)
    }
    override suspend fun updateSmartAlarmRange(range: Int) {
        sleepSettingDao.updateSmartAlarmRange(range)
    }
    override suspend fun updateSound(sound: Alarm.Sound) {
        sleepSettingDao.updateSound(sound)
    }
    override suspend fun updateReminderTime(hour: Int, minute: Int) {
        sleepSettingDao.updateReminderTime(hour, minute)
    }
    override suspend fun updateReminderEnabled(isEnabled: Boolean) {
        sleepSettingDao.updateReminderEnabled(isEnabled)
    }
    override fun observeSettings(): Flow<SleepSetting> = sleepSettingDao
            .observeAlarm()
            .map { entity ->
                // 아직 한 번도 저장된 적 없는 행(row)이면 null이 온다 — SQL 스키마의 기본값과
                // 같은 값으로 채운다(최초 실행 직후, upsertAlarm이 한 번도 불리기 전).
                entity?.toDomain() ?: SleepSetting(
                    alarm = Alarm(
                        hour = 7,
                        minute = 30,
                        isEnabled = false,
                        isSmartAlarmEnabled = false,
                        smartAlarmRange = 15,
                        sound = Alarm.Sound.DEFAULT,
                    ),
                    reminder = Reminder(hour = 23, minute = 0, isEnabled = false),
                )
            }
}