package com.soundsleeper.app.domain.model

import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.title_alarm_bird
import kotlinx.serialization.Serializable

data class SleepSetting(
    val alarm: Alarm,
    val reminder: Reminder
)
data class Alarm(
    val hour: Int,
    val minute: Int,

    val isEnabled: Boolean,
    val isSmartAlarmEnabled: Boolean,
    val smartAlarmRange: Int,

    val sound: Sound,
) {
    @Serializable
    data class Sound(
        val id: String = "",
        val titleRes: String,
        val filePath: String,
        val volume: Float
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
data class Reminder(
    val hour: Int,
    val minute: Int,
    val isEnabled: Boolean,
)