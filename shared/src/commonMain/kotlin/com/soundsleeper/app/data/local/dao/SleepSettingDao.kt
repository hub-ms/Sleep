package com.soundsleeper.app.data.local.dao
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.soundsleeper.app.data.local.SleepSettingEntity
import com.soundsleeper.app.data.local.generated.SleepDatabase
import com.soundsleeper.app.domain.model.Alarm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
class SleepSettingDao(
    db: SleepDatabase
) {
    private val queries = db.sleepSettingEntityQueries
    // 🐛 버그 수정: 알람 설정의 쓰기(upsertAlarm/updateXxx, 전부 이 DAO를 거쳐 DB에 쓴다)와
    // 읽기(observeSettings)가 완전히 다른 저장소(prefs)를 보고 있어서, 사용자가 실제로
    // 바꾼 알람 시각/on-off/소리/진동이 반영되지 않고 항상 기본값만 읽혔다. DB가 유일한
    // 쓰기 대상이므로 읽기도 여기서 해야 한다.
    fun observeAlarm(): Flow<SleepSettingEntity?> =
        queries.getAlarm()
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
    // 기본값 행 시딩(DatabaseHolder.seedDefaultAlarmIfMissing)은 다른 테이블들과 같은 자리인
    // DatabaseHolder.buildDatabase()에서 처리한다 — 위 observeAlarm 주석 참고.
    fun upsertAlarm(
        hour: Int,
        minute: Int,
        isEnabled: Boolean,
        isSmartAlarmEnabled: Boolean,
        smartAlarmRange: Int,
        sound: Alarm.Sound
    ) {
        queries.upsertAlarm(
            alarmHour = hour,
            alarmMinute = minute,
            isAlarmEnabled = isEnabled,
            isSmartAlarmEnabled = isSmartAlarmEnabled,
            smartAlarmRange = smartAlarmRange,
            sound = sound
        )
    }
    fun updateAlarmTime(hour: Int, minute: Int) {
        queries.updateAlarmTime(alarmHour = hour, alarmMinute = minute)
    }
    fun updateEnabled(isEnabled: Boolean) {
        queries.updateEnabled(isEnabled)
    }
    fun updateSmartAlarmEnabled(isEnabled: Boolean) {
        queries.updateSmartAlarmEnabled(isEnabled)
    }
    fun updateSmartAlarmRange(range: Int) {
        queries.updateSmartAlarmRange(range)
    }
    fun updateSound(sound: Alarm.Sound) {
        queries.updateSound(sound)
    }
    fun updateReminderTime(hour: Int, minute: Int) {
        queries.updateReminderTime(reminderHour = hour, reminderMinute = minute)
    }
    fun updateReminderEnabled(isEnabled: Boolean) {
        queries.updateReminderEnabled(isEnabled)
    }
}