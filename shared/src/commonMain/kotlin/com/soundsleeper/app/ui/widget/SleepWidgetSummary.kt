package com.soundsleeper.app.ui.widget

import com.soundsleeper.app.domain.model.SleepSession
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlin.math.roundToInt

/**
 * 홈 화면 위젯에 그릴 문구 묶음.
 * @property headline 큰 글씨 한 줄(예: "어젯밤 7시간 12분")
 * @property detail 작은 글씨 설명(수면 효율, 또는 프리미엄 브리핑 문장)
 */
data class SleepWidgetSummary(
    val headline: String,
    val detail: String,
)

/**
 * 위젯 문구를 만드는 순수 함수 모음. 안드로이드 위젯(androidApp `SleepWidgetProvider`)이
 * 데이터를 모은 뒤 이 함수로 문구를 정하고, 그 규칙은 commonTest에서 검증한다.
 */
object SleepWidgetSummaryFormatter {

    /** 아직 측정 기록이 없을 때의 큰 글씨. */
    const val EMPTY_HEADLINE = "오늘 밤 첫 수면을 기록해 보세요"

    /** 아직 측정 기록이 없을 때의 설명. */
    const val EMPTY_DETAIL = "아래 버튼을 누르면 바로 수면 측정을 시작해요"

    /**
     * @param latest 가장 최근 수면 기록(없으면 null)
     * @param briefing 서버 브리핑 문장. 프리미엄이고 받아 온 게 있을 때만 설명 자리에 쓴다.
     * @param isPremium 프리미엄 구독 여부
     * @param today 기기 기준 오늘 날짜. 최근 기록이 어젯밤인지, 며칠 전인지 표현하는 데 쓴다.
     */
    fun summarize(
        latest: SleepSession?,
        briefing: String?,
        isPremium: Boolean,
        today: LocalDate,
    ): SleepWidgetSummary {
        if (latest == null) return SleepWidgetSummary(EMPTY_HEADLINE, EMPTY_DETAIL)

        val sleptMinutes = with(latest.duration) { lightMinutes + deepMinutes + remMinutes }
            .roundToInt()
            .coerceAtLeast(0)
        val headline = "${dayLabel(latest.date, today)} ${sleptMinutes / 60}시간 ${sleptMinutes % 60}분"

        val detail = briefing?.takeIf { isPremium && it.isNotBlank() }
            ?: "수면 효율 ${latest.sleepEfficiency}% · ${latest.wakeCount}번 깼어요"

        return SleepWidgetSummary(headline, detail)
    }

    /**
     * 기록 날짜를 오늘 기준으로 부른다. 수면 기록의 날짜는 "측정을 시작한 날"이라,
     * 어제(또는 자정을 넘겨 오늘) 시작했으면 "어젯밤", 이틀 전이면 "그저께 밤", 그보다 오래되면 "N일 전"이다.
     */
    internal fun dayLabel(sessionDate: LocalDate, today: LocalDate): String {
        val days = sessionDate.daysUntil(today)
        return when {
            days <= 1 -> "어젯밤"
            days == 2 -> "그저께 밤"
            else -> "${days}일 전"
        }
    }
}
