package com.somniwave.app.domain.model

import com.somniwave.app.resources.Res
import com.somniwave.app.resources.title_alarm_bird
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
    /** 알람 소리(애셋 id, 제목 리소스 키, 파일 경로, 음량). */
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
            // 🐛 버그 수정: id가 "default_sound"였는데, 재생 경로(AndroidMusicPlayer.play)는
            // filePath가 아니라 "${type.prefix}$id"로 애셋 경로를 직접 조립한다
            // (예: "alarm_bird") — "default_sound"에 대응하는 alarm_default_sound.ogg
            // 파일이 없어 ExoPlayer가 조용히 실패해 알람 소리가 안 울렸다. 실제 존재하는
            // 파일(alarm_bird.ogg)의 id로 맞춘다.
            val DEFAULT = Sound(
                id = "bird",
                titleRes = Res.string.title_alarm_bird.toString(),
                filePath = "files/alarm_bird.ogg",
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