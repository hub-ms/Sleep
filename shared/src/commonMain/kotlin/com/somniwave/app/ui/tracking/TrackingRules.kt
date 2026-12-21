package com.somniwave.app.ui.tracking

/** 임시 QA 설정: 리포트 생성을 허용할 최소 측정 시간(분). */
const val MIN_REPORT_TRACKING_MINUTES = 1

/** [elapsedMillis] 동안 측정한 세션이 리포트를 만들기엔 너무 짧은지. */
fun isTooShortForReport(elapsedMillis: Long): Boolean =
    elapsedMillis < MIN_REPORT_TRACKING_MINUTES * 60_000L
