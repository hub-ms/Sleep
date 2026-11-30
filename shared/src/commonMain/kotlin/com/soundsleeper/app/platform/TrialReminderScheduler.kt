package com.soundsleeper.app.platform

/** 무료 체험 종료 전 안내 알림을 OS에 예약하는 창구(한 번만 울리는 알림, 기존 예약은 대체). */
interface TrialReminderScheduler {
    /** [triggerAtMillis]에 체험 종료 안내 알림을 띄우도록 예약한다. */
    fun schedule(triggerAtMillis: Long)
    /** 예약된 체험 종료 안내를 취소한다. */
    fun cancel()
}
