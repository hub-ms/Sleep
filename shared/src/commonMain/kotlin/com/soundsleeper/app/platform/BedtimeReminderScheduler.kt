package com.soundsleeper.app.platform

/** 매일 정해진 시각의 취침 알림을 OS에 예약한다. */
interface BedtimeReminderScheduler {
    /** 매일 [hour]:[minute]에 울리도록 예약한다(기존 예약은 대체). */
    fun schedule(hour: Int, minute: Int)
    /** 예약된 취침 알림을 취소한다. */
    fun cancel()
}
