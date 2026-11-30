package com.soundsleeper.app.ui.tracking

/** 리포트를 만들 수 있는 최소 측정 시간(분). AndroidTrackingManager.MIN_TRACKING_MINUTES 와 같은 값. */
const val MIN_REPORT_TRACKING_MINUTES = 30

/** [elapsedMillis] 동안 측정한 세션이 리포트를 만들기엔 너무 짧은지. */
fun isTooShortForReport(elapsedMillis: Long): Boolean =
    elapsedMillis < MIN_REPORT_TRACKING_MINUTES * 60_000L
