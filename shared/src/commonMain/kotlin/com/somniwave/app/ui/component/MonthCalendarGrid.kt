package com.somniwave.app.ui.component

import androidx.compose.foundation.background
import kotlinx.datetime.todayIn
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.report_weekday_fri
import com.somniwave.app.resources.report_weekday_mon
import com.somniwave.app.resources.report_weekday_sat
import com.somniwave.app.resources.report_weekday_sun
import com.somniwave.app.resources.report_weekday_thu
import com.somniwave.app.resources.report_weekday_tue
import com.somniwave.app.resources.report_weekday_wed
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.body
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource
import kotlin.to

/**
 * 월간 달력 격자 — ReportScreen.kt의 `Calendar`/`CalendarDayCell`에서 "날짜 칸 그리기"
 * 부분만 떼어내 `ReportContract.State`에 묶이지 않게 했다. 스와이프 제스처, 주간/월간
 * 토글, 접근성 커스텀 액션 등 리포트 화면 전용 동작은 그대로 `ReportScreen.kt`의
 * `Calendar`에 남아 있고, 여기는 순수 격자 렌더링만 담당한다 — 계정 화면의 연속
 * 기록 카드처럼 리포트 상태가 없는 곳에서도 같은 모양의 달력을 쓸 수 있게 하기 위함이다.
 */
@Composable
fun MonthCalendarGrid(
    displayMonth: LocalDate,
    selectedDate: LocalDate,
    markedDates: Set<LocalDate>,
    dailyScores: Map<LocalDate, Int>,
    onDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    showWeekdayHeader: Boolean = true,
    // 리포트 화면의 "프리뷰(데모 데이터)" 모드처럼, 실제 markedDates와 무관하게
    // 보이는 모든 날짜를 기록 있는 날로 취급해야 할 때 쓴다.
    treatAllAsMarked: Boolean = false,
    /**
     * 날짜 줄 간격을 줄인 촘촘한 격자. 계정 화면처럼 달력 아래에 버튼이 있어 6주짜리 달에서도
     * 아래가 잘리지 않아야 하는 곳에서 쓴다(줄 높이 44dp → 36dp).
     */
    compact: Boolean = false,
) {
    val firstDayOfMonth = LocalDate(displayMonth.year, displayMonth.month, 1)
    val firstDayOfWeekNum = firstDayOfMonth.dayOfWeek.isoDayNumber
    val calendarStartDate = firstDayOfMonth.minus((firstDayOfWeekNum - 1).toLong(), DateTimeUnit.DAY)
    val daysInMonth = firstDayOfMonth
        .plus(1, DateTimeUnit.MONTH)
        .minus(1, DateTimeUnit.DAY)
        .day
    val monthCellCount = (((firstDayOfWeekNum - 1) + daysInMonth + 6) / 7) * 7
    val monthDates = (0 until monthCellCount).map { calendarStartDate.plus(it.toLong(), DateTimeUnit.DAY) }
    val weeks = monthDates.chunked(7)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showWeekdayHeader) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val weekdayLabels = listOf(
                    stringResource(Res.string.report_weekday_mon),
                    stringResource(Res.string.report_weekday_tue),
                    stringResource(Res.string.report_weekday_wed),
                    stringResource(Res.string.report_weekday_thu),
                    stringResource(Res.string.report_weekday_fri),
                    stringResource(Res.string.report_weekday_sat),
                    stringResource(Res.string.report_weekday_sun),
                )
                weekdayLabels.forEach { day ->
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = day,
                            style = MaterialTheme.typography.body,
                            color = SleepTheme.textSecondary
                        )
                    }
                }
            }
        }
        weeks.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                week.forEach { date ->
                    val hasData = treatAllAsMarked || date in markedDates
                    MonthCalendarDayCell(
                        modifier = Modifier.height(if (compact) COMPACT_ROW_HEIGHT else ROW_HEIGHT).weight(1f),
                        date = date,
                        compact = compact,
                        isSelected = date == selectedDate,
                        hasData = hasData,
                        score = if (hasData) dailyScores[date] ?: 0 else null,
                        onClick = { onDateSelected(date) },
                    )
                }
            }
        }
    }
}

/** 날짜 칸 하나. 선택한 날짜는 굵게 표시하고, 오늘은 채우지 않은 2dp 고리로 강조한다. */
@Composable
fun MonthCalendarDayCell(
    date: LocalDate,
    isSelected: Boolean,
    hasData: Boolean,
    score: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val today = kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault())
    val isToday = date == today
    val isSelectedNonToday = isSelected && !isToday
    val isInCurrentMonth = date.year == today.year && date.month == today.month
    Box(
        modifier = if (hasData) modifier.clickable(onClick = onClick) else modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 26.dp else 28.dp)
                    .then(
                        when {
                            isToday -> Modifier.border(2.dp, primary, CircleShape)
                            isSelectedNonToday -> Modifier.background(primary, CircleShape)
                            else -> Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = date.day.toString(),
                    style = MaterialTheme.typography.body.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = when {
                        isSelectedNonToday -> SleepTheme.onPrimary
                        isInCurrentMonth -> SleepTheme.textPrimary
                        else -> SleepTheme.textTertiary
                    }
                )
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (hasData) SleepTheme.secondary else Color.Transparent)
            )
        }
    }
}

private val ROW_HEIGHT = 44.dp

/** 촘촘한 격자 줄 높이: 숫자 원 26 + 간격 2 + 점수 점 8. */
private val COMPACT_ROW_HEIGHT = 36.dp
