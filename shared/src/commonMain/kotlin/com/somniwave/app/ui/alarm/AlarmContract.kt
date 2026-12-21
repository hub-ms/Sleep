package com.somniwave.app.ui.alarm

import com.somniwave.app.domain.model.Alarm
import com.somniwave.app.util.ResourceMapper
import kotlinx.datetime.LocalTime

/** 기상 알람·취침 알림 설정과 알람 울림 화면의 MVI 계약. */
object AlarmContract {
    const val MIN_ALARM_VOLUME = 0.1f

    /** 알람 시각·소리·음량, 스마트 알람, 취침 알림 설정과 재생 상태. */
    data class State(
        val isAlarmEnabled: Boolean = true,
        val isAlarmPlaying: Boolean = false,
        val isAlarmPreviewPlaying: Boolean = false,
        val alarmHour: Int = 7,
        val alarmMinute: Int = 30,
        val wakeUpTime: LocalTime? = null,

        val alarmSounds: List<Alarm.Sound> = listOf(
            Alarm.Sound("alarm_bronze_tower", ResourceMapper.getAlarmTitleRes("alarm_bronze_tower").toString(), "files/alarm_bronze_tower.ogg", 0.8f),
            Alarm.Sound("alarm_celesta_steps", ResourceMapper.getAlarmTitleRes("alarm_celesta_steps").toString(), "files/alarm_celesta_steps.ogg", 0.8f),
            Alarm.Sound("alarm_crystal_signal", ResourceMapper.getAlarmTitleRes("alarm_crystal_signal").toString(), "files/alarm_crystal_signal.ogg", 0.8f),
            Alarm.Sound("alarm_harmonic_cascade", ResourceMapper.getAlarmTitleRes("alarm_harmonic_cascade").toString(), "files/alarm_harmonic_cascade.ogg", 0.8f),
            Alarm.Sound("alarm_rising_marimba", ResourceMapper.getAlarmTitleRes("alarm_rising_marimba").toString(), "files/alarm_rising_marimba.ogg", 0.8f),
            Alarm.Sound("alarm_soft_digital", ResourceMapper.getAlarmTitleRes("alarm_soft_digital").toString(), "files/alarm_soft_digital.ogg", 0.8f),
            Alarm.Sound("alarm_warm_horn", ResourceMapper.getAlarmTitleRes("alarm_warm_horn").toString(), "files/alarm_warm_horn.ogg", 0.8f),
        ),
        val selectedAlarmSound: Alarm.Sound = alarmSounds.firstOrNull {
            it.id == "alarm_bronze_tower" || it.titleRes == ResourceMapper.getAlarmTitleRes("alarm_bronze_tower").toString()
        } ?: alarmSounds.firstOrNull() ?: Alarm.Sound.DEFAULT,
        val systemVolume: Float = 0.3f,
        val appVolume: Float = 0.3f,
        /** 소리 없이 진동으로 깨운다. 켜져 있으면 음량은 0이고 슬라이더는 잠긴다. */
        val isVibrationEnabled: Boolean = false,

        val isSmartAlarmEnabled: Boolean = false,
        /** 출시 범위 스위치. false면 스마트 알람 토글·범위 UI를 숨긴다. */
        val isSmartAlarmAvailable: Boolean = true,
        /** 무료 사용자라 스마트 알람이 잠겨 있다(토글 꺼짐 고정 + 안내 문구). */
        val isSmartAlarmLocked: Boolean = false,
        val smartAlarmRangeList: List<Int> = listOf(15, 30, 60),
        val selectedSmartAlarmRange: Int = smartAlarmRangeList.first(),


        val isReminderEnabled: Boolean = true,

        val reminderHour: Int = 23,
        val reminderMinute: Int = 0,
    )
    /** 알람 설정 화면과 기상 화면의 사용자 동작. */
    sealed class Intent {
        /** 기상 알람을 켜고 끈다. */
        object ToggleAlarm : Intent()
        /** 알람 시(0~23)를 바꾼다. */
        data class ChangeAlarmHour(val hour: Int) : Intent()
        /**
         * 알람 시각을 한 번에 정한다(측정 중 확인 팝업·바텀시트에서). [enable] 이 true 면 꺼져 있던 알람도 켠다.
         * 피커의 분 한 바퀴→시 넘김 계산 없이 고른 값 그대로 저장한다.
         */
        data class SetAlarmTime(val hour: Int, val minute: Int, val enable: Boolean = false) : Intent()
        /** 알람 분을 바꾼다. [globalIndex]는 무한 스크롤 피커의 위치로, 분이 한 바퀴 돌면 시를 넘기는 데 쓴다. */
        data class ChangeAlarmMinute(val minute: Int, val globalIndex: Int) : Intent()
        /** 취침 알림 시를 바꾼다. */
        data class ChangeReminderHour(val hour: Int) : Intent()
        /** 취침 알림 분을 바꾼다([globalIndex]는 알람 분과 같은 의미). */
        data class ChangeReminderMinute(val minute: Int, val globalIndex: Int) : Intent()
        /** 알람 소리 미리듣기를 멈춘다. */
        object StopAlarmPreview : Intent()
        /** 울리는 알람을 끄고 측정을 마친다(기상 화면). */
        object StopAlarm: Intent()


        /** 알람 소리를 고르고 미리 들려준다. */
        data class SelectAlarmSound(val sound: Alarm.Sound) : Intent()
        /** 알람 음량 슬라이더 값(0~1)을 바꾼다. */
        data class ChangeVolume(val volume: Float) : Intent()
        /** 진동 알람을 켜고 끈다. 켜면 음량을 0으로, 끄면 직전 음량으로 돌린다. */
        object ToggleVibration : Intent()

        /** 스마트 알람을 켜고 끈다. */
        object ToggleSmartAlarm : Intent()
        /** 스마트 알람 범위(분)를 고른다. */
        data class SelectSmartAlarmRange(val range: Int): Intent()
        /** 취침 알림을 켜고 끈다(예약도 함께 걸거나 취소한다). */
        data class ToggleSleepReminder(val enabled: Boolean) : Intent()
        /** 취침 알림을 [hour]:[minute]에 맞추고 켠다(홈의 수면 빚 카드 "이 시각에 알림 받기"). */
        data class SetBedtimeReminder(val hour: Int, val minute: Int) : Intent()
    }
    /** 알람을 끈 뒤의 화면 이동. */
    sealed class Effect {
        /** 무료 사용자가 프리미엄 전용 설정(스마트 알람)을 눌렀다. */
        data object NavigateToPaywall : Effect()
        /** 측정 기록이 저장되지 않았으면 홈으로. */
        object NavigateToHome: Effect()
        /** 저장된 세션 리포트로. */
        data class NavigateToReport(val sessionId: String?) : Effect()
    }
}

