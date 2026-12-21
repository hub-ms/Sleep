package com.somniwave.app.util

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime

/** 날짜·시간 표시 문자열과 타이머 흐름 도우미. */
object DateTimeUtil {
    /** [period]마다 신호를 내는 무한 흐름(경과 시간 표시 갱신용). 구독을 끊으면 멈춘다. */
    @ExperimentalTime
    fun tickerFlow(period: Duration): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(period.inWholeMilliseconds.milliseconds)
        }
    }
    /** 경과 시간을 한 시간 이상이면 "N시간 M분", 아니면 "M분 S초"로 만든다. */
    fun formatElapsedTimeFromMillis(milliSeconds: Long): String {
        val seconds = (milliSeconds / 1000) % 60
        val minutes = (milliSeconds / (1000 * 60)) % 60
        val hours = (milliSeconds / (1000 * 60 * 60))
        return if (hours > 0) {
            "${hours}시간 ${minutes}분"
        } else {
            "${minutes}분 ${seconds}초"
        }
    }
    /** 리포트 머리글용 날짜("2026.11.21(토)"). */
    fun formatDate(date: LocalDate): String {
        val year = date.year
        val month = date.month
        val day = date.day
        val dayOfWeek: DayOfWeek = date.dayOfWeek

        val weekDay = when (dayOfWeek) {
            DayOfWeek.MONDAY -> "월"
            DayOfWeek.TUESDAY -> "화"
            DayOfWeek.WEDNESDAY -> "수"
            DayOfWeek.THURSDAY -> "목"
            DayOfWeek.FRIDAY -> "금"
            DayOfWeek.SATURDAY -> "토"
            DayOfWeek.SUNDAY -> "일"
        }

        return "${year}.${month.number.pad()}.${day.pad()}(${weekDay})"
    }
    /** 달력 월 머리글("2026.11"). */
    fun formatCalendarMonth(date: LocalDate): String {
        val year = date.year
        val month = date.month

        return "${year}.${month.number.pad()}"
    }
    /** 달력 주 머리글(그 주 월요일~일요일, "2026.11.16~2026.11.22"). */
    fun formatCalendarWeek(date: LocalDate): String {
        val monday = date.minus(date.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
        val sunday = monday.plus(6, DateTimeUnit.DAY)

        return "${monday.year.pad()}.${monday.month.number.pad()}.${monday.day.pad()}~${sunday.year.pad()}.${sunday.month.number.pad()}.${sunday.day.pad()}"
    }
    // 🎨 UI/UX 개편: "주간 x축 라벨은 일자만" — "월/일"은 주간 차트처럼 폭이 좁은 7칸에서
    // 겹치거나 줄어들어 읽기 어려웠다. 같은 주 안에서는 월이 바뀌는 경우가 거의 없어
    // 일자만으로도 어느 날인지 충분히 구분된다.
    fun formatDateLabel(date: LocalDate): String {
        return "${date.day}"
    }
    /** "오전 7:30" 형식. */
    fun LocalDateTime.toAmPmTimeString(): String {
        val amPm = if (this.hour < 12) "오전" else "오후"
        val displayHour = when {
            this.hour == 0 -> 12
            this.hour > 12 -> this.hour - 12
            else -> this.hour
        }
        return "$amPm ${displayHour.pad()}:${this.minute.pad()}"
    }
    /** "07:30" 형식. */
    fun LocalDateTime.to24TimeString(): String = "${this.hour.pad()}:${this.minute.pad()}"
    /** 하루 중 분(음수·24시간 초과 허용)을 오늘 날짜의 그 시각으로 바꾼다. */
    fun Int.toLocalDateTime(): LocalDateTime {
        // 자정 앞으로 넘어가는 값(예: 00:10 - 15분 = -5)도 23:55 가 되게 내림 나눗셈을 쓴다.
        val h = this.floorDiv(60).mod(24)
        val m = this.mod(60)
        val today = Clock.System.now()
            .toLocalDateTime(TimeZone.currentSystemDefault()).date
        return LocalDateTime(today, LocalTime(h, m))
    }
    // hourUnit/minuteUnit 기본값은 한국어다. Compose 리소스는 @Composable/suspend 컨텍스트에서만
    // 읽을 수 있는데 이 함수는 그런 제약 없이 여러 곳(ViewModel 포함일 수 있음)에서 불리므로,
    // 번역된 단위가 필요한 호출부(화면)만 stringResource 로 읽은 값을 인자로 넘기고
    // 그 외 호출부는 그대로 두어도 깨지지 않게 한다.
    fun formatSleepDurationFromMillis(
        totalMillis: Long?,
        hourUnit: String = "시간",
        minuteUnit: String = "분",
    ): String {
        if (totalMillis == null) return ""

        val totalMinutes = (totalMillis / 60000.0).roundToLong()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60

        return when {
            hours == 0L -> "${minutes}$minuteUnit"
            else -> "${hours}$hourUnit ${minutes}$minuteUnit"
        }
    }
    /**
     * 수면 음악 카드에 쓰는 경과/잔여 시간. 한 시간이 넘으면 시 자리를 붙인다.
     *
     * 예전에는 분/초 두 칸뿐이라 세 시간짜리 밤이 `180:00` 으로 찍혔다 — 밤새 트는 음악에
     * 쓰는 포맷이라 한 시간 초과가 예외가 아니라 기본이다.
     */
    fun formatSleepMusicSeconds(seconds: Int): String {
        val safeSeconds = seconds.coerceAtLeast(0)
        val hours = safeSeconds / 3600
        val minutes = (safeSeconds % 3600) / 60
        val secs = safeSeconds % 60
        return if (hours > 0) "$hours:${minutes.pad()}:${secs.pad()}"
        else "${minutes.pad()}:${secs.pad()}"
    }
    /** 두 자리로 0을 채운다. */
    private fun Int.pad() = toString().padStart(2, '0')
}