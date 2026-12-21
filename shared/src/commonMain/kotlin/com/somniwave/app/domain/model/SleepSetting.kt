package com.somniwave.app.domain.model

import com.somniwave.app.resources.Res
import com.somniwave.app.resources.title_alarm_bronze_tower
import kotlinx.serialization.Serializable

/** 알람과 취침 알림 설정 묶음. */
data class SleepSetting(
    val alarm: Alarm,
    val reminder: Reminder
)
/** 기상 알람 설정(시각, 사용 여부, 스마트 알람, 소리). */
data class Alarm(
    val hour: Int,
    val minute: Int,

    val isEnabled: Boolean,
    val isSmartAlarmEnabled: Boolean,
    val smartAlarmRange: Int,

    val sound: Sound,
) {
    /** 알람 소리(리소스 id, 제목 리소스 키, Android raw OGG 참조 키, 음량). */
    @Serializable
    data class Sound(
        val id: String = "",
        val titleRes: String,
        val filePath: String,
        val volume: Float,
        /** 소리 대신 진동으로 깨운다. 켜면 음량은 0으로 둔다(예전 JSON 에는 없어서 기본 false). */
        val vibrate: Boolean = false,
    ) {
        companion object {
            // 기본 알람은 신규 번들 OGG 7곡 중 첫 번째 파일을 사용한다.
            val DEFAULT = Sound(
                id = "alarm_bronze_tower",
                titleRes = Res.string.title_alarm_bronze_tower.toString(),
                filePath = "files/alarm_bronze_tower.ogg",
                volume = 0.5f
            )
        }
    }
}
/** 취침 알림 설정(시각, 사용 여부). */
data class Reminder(
    val hour: Int,
    val minute: Int,
    val isEnabled: Boolean,
)