package com.soundsleeper.app.platform

/** 기기의 알람 음량(STREAM_ALARM)을 읽고 바꾸는 창구. 알람 설정 화면의 음량 슬라이더가 쓴다. */
interface AudioSystem {
    /** 현재 알람 음량(0~1). */
    fun getSystemAlarmVolume(): Float
    /** 알람 음량을 0~1 비율로 설정한다. */
    fun setSystemAlarmVolume(volume: Float)
    /** 사용자가 하드웨어 버튼 등으로 음량을 바꾸면 [onChanged]로 알린다. 한 번에 관찰자 하나만 둔다. */
    fun observeVolumeChanges(onChanged: (Float) -> Unit)
    /** [observeVolumeChanges]로 등록한 관찰자를 해제한다. */
    fun unregisterVolumeObserver()
}