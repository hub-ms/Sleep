package com.soundsleeper.app.platform

/**
 * 측정 포그라운드 서비스의 1초 폴링 루프와 별개로, OS 레벨 알람을 기상 예정 시각에
 * 백업으로 예약해 두는 창구. 정상 경로([AndroidTrackingManager.triggerWakeAlarm])가
 * 먼저 울리면 반드시 [cancel]로 취소된다 — 여기까지 실제로 fire된다는 건 그 정상 경로를
 * 맡고 있던 프로세스가 죽었다는 뜻이다.
 */
interface WakeAlarmScheduler {
    fun schedule(sessionId: String, triggerAtMillis: Long)
    fun cancel()
}
