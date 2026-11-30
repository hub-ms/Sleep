package com.soundsleeper.app.ui.widget

import com.soundsleeper.app.testing.TestModels
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class SleepWidgetSummaryFormatterTest {

    private val today = LocalDate(2026, 11, 22)

    @Test
    fun `기록이 없으면 첫 측정을 권하는 문구를 보여준다`() {
        val summary = SleepWidgetSummaryFormatter.summarize(latest = null, briefing = "무시됨", isPremium = true, today = today)

        assertEquals(SleepWidgetSummaryFormatter.EMPTY_HEADLINE, summary.headline)
        assertEquals(SleepWidgetSummaryFormatter.EMPTY_DETAIL, summary.detail)
    }

    @Test
    fun `큰 글씨는 얕은+깊은+REM 시간을 합쳐 시간과 분으로 보여준다`() {
        val session = TestModels.session(lightMinutes = 250.0, deepMinutes = 70.5, remMinutes = 51.7) // 372.2분

        val summary = SleepWidgetSummaryFormatter.summarize(session, briefing = null, isPremium = false, today = today)

        assertEquals("어젯밤 6시간 12분", summary.headline)
    }

    @Test
    fun `무료 사용자는 브리핑이 있어도 효율과 각성 횟수를 보여준다`() {
        val session = TestModels.session(sleepEfficiency = 81, wakeCount = 3)

        val summary = SleepWidgetSummaryFormatter.summarize(session, briefing = "프리미엄 문장", isPremium = false, today = today)

        assertEquals("수면 효율 81% · 3번 깼어요", summary.detail)
    }

    @Test
    fun `프리미엄 사용자는 브리핑 문장을 설명 자리에 쓴다`() {
        val summary = SleepWidgetSummaryFormatter.summarize(
            TestModels.session(), briefing = "깊고 안정적인 밤이었어요.", isPremium = true, today = today,
        )

        assertEquals("깊고 안정적인 밤이었어요.", summary.detail)
    }

    @Test
    fun `프리미엄이라도 브리핑이 비어 있으면 기본 설명으로 돌아간다`() {
        val summary = SleepWidgetSummaryFormatter.summarize(
            TestModels.session(sleepEfficiency = 90, wakeCount = 0), briefing = "  ", isPremium = true, today = today,
        )

        assertEquals("수면 효율 90% · 0번 깼어요", summary.detail)
    }

    @Test
    fun `측정 시작일이 오늘로부터 얼마나 지났는지에 따라 날짜 표현이 바뀐다`() {
        assertEquals("어젯밤", SleepWidgetSummaryFormatter.dayLabel(LocalDate(2026, 11, 22), today)) // 자정 넘겨 시작
        assertEquals("어젯밤", SleepWidgetSummaryFormatter.dayLabel(LocalDate(2026, 11, 21), today))
        assertEquals("그저께 밤", SleepWidgetSummaryFormatter.dayLabel(LocalDate(2026, 11, 20), today))
        assertEquals("5일 전", SleepWidgetSummaryFormatter.dayLabel(LocalDate(2026, 11, 17), today))
    }
}
