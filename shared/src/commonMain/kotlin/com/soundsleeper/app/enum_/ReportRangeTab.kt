package com.soundsleeper.app.enum_

import com.soundsleeper.app.ComponentResource
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.report_range_today
import com.soundsleeper.app.resources.report_range_week
import com.soundsleeper.app.resources.report_range_month
import org.jetbrains.compose.resources.StringResource

/** 리포트 기간 탭(오늘/이번 주/이번 달)과 라벨 리소스. */
enum class ReportRangeTab(override val resId: StringResource) : ComponentResource {
    TODAY(Res.string.report_range_today),
    WEEK(Res.string.report_range_week),
    MONTH(Res.string.report_range_month),
}