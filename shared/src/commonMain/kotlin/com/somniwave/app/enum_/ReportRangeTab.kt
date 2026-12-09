package com.somniwave.app.enum_

import com.somniwave.app.ComponentResource
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.report_range_today
import com.somniwave.app.resources.report_range_week
import com.somniwave.app.resources.report_range_month
import org.jetbrains.compose.resources.StringResource

/** 리포트 기간 탭(오늘/이번 주/이번 달)과 라벨 리소스. */
enum class ReportRangeTab(override val resId: StringResource) : ComponentResource {
    TODAY(Res.string.report_range_today),
    WEEK(Res.string.report_range_week),
    MONTH(Res.string.report_range_month),
}