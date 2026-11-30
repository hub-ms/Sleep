package com.soundsleeper.app.ui.component

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.report_weekday_fri
import com.soundsleeper.app.resources.report_weekday_mon
import com.soundsleeper.app.resources.report_weekday_sat
import com.soundsleeper.app.resources.report_weekday_sun
import com.soundsleeper.app.resources.report_weekday_thu
import com.soundsleeper.app.resources.report_weekday_tue
import com.soundsleeper.app.resources.report_weekday_wed
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.getColorForScore
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource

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
                            style = MaterialTheme.typography.bodyText,
                            fontWeight = FontWeight.Medium,
                            color = onBackground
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
                        modifier = Modifier.height(44.dp).weight(1f),
                        date = date,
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

/**
 * 날짜 칸 하나. 오늘과 선택된 날짜 모두 primary로 채운 원으로 표시한다(오늘이면서
 * 선택된 날은 자연히 같은 색으로 보인다). 기록이 없는 날은 숫자를 흐리게, 점수 점은
 * 투명하게 둔다.
 */
@Composable
fun MonthCalendarDayCell(
    date: LocalDate,
    isSelected: Boolean,
    hasData: Boolean,
    isCurrentMonth: Boolean = true,
    score: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scoreColor = SleepTheme.score
    Box(
        modifier = if (hasData) modifier.clickable(onClick = onClick) else modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .then(
                        when {
                            isSelected -> Modifier.background(primary, CircleShape)
                            else -> Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = date.day.toString(),
                    style = MaterialTheme.typography.bodyText,
                    fontWeight = FontWeight.Normal,
                    color = if (hasData && isCurrentMonth) onBackground else onBackground.copy(alpha = 0.35f)
                )
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (hasData && score != null) scoreColor.getColorForScore(score)
                        else Color.Transparent
                    )
            )
        }
    }
}
