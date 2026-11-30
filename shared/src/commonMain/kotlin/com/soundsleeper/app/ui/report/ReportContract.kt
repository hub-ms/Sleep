package com.soundsleeper.app.ui.report

import com.soundsleeper.app.util.SleepAdviceAnalyzer
import com.soundsleeper.app.domain.insight.MusicEffectAnalyzer
import com.soundsleeper.app.domain.insight.SleepDebtCalculator
import com.soundsleeper.app.domain.insight.WakeCauseAnalyzer
import com.soundsleeper.app.domain.model.EnvironmentFeature
import com.soundsleeper.app.domain.model.SleepStage
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.math.roundToInt

/** 리포트 화면의 MVI 계약. */
object ReportContract {
    /** 취침시각 median-split 비교([ReportData.lateBedtimeDeepSleepRatioDeltaPp])에 필요한 최소 표본(쪽당). */
    private const val MIN_CORRELATION_SAMPLES = 3


    /** 고른 날짜, 그날·이전 기간 리포트, 달력 표시, 미리보기 여부, AI 조언 상태. */
    data class State(
        val date: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault()),
        val isCalendarExpanded: Boolean = false,
        val isPreview: Boolean = true,
        /**
         * 이 사용자가 수면 측정을 한 번이라도 한 적이 있는지.
         * isPreview 는 "선택한 날짜 주변 창에 세션이 없음"이고 sessionDates 는 프리뷰일 때
         * 데모 날짜로 채워지므로, 둘 다 이 판별에는 쓸 수 없어 따로 둔다.
         */
        val hasAnySession: Boolean = false,
        /**
         * 방금 끝난 측정의 세션을 기다리는 중.
         *
         * 저장은 측정 종료 후 백그라운드에서 분석까지 끝내고 커밋되므로 리포트 화면이 먼저
         * 열릴 수 있다. 그 사이에 "세션 없음"으로 단정해 데모 데이터를 띄워버리면, 잠시 뒤
         * 저장이 끝나도 다시 조회하는 곳이 없어 측정 결과가 영영 안 보인다.
         */
        val isAwaitingSession: Boolean = false,
        /** 열라고 지시받은 세션을 끝내 찾지 못함(측정 시간 부족, 분석 실패 등). */
        val sessionUnavailable: Boolean = false,
        val sessionDates: Set<LocalDate> = emptySet(),
        val reportData: ReportData? = null,
        val weeklyChartData: ReportData? = null,
        val prevDayReportData: ReportData? = null,
        val prevWeeklyChartData: ReportData? = null,
        /** 캘린더가 펼쳐 보여주는 달의 수면 요약(평균). 전월 비교 카드에 쓴다. */
        val monthlyChartData: ReportData? = null,
        val prevMonthlyChartData: ReportData? = null,
        val showDeleteDialog: Boolean = false,
        val pendingDeleteSessionId: String? = null,
        /**
         * 최근 N일 평균. "나의 최근 수면과 비교" 영역에서 오늘과 견주는 기준이다.
         * 타 사용자 집계가 아니라 본인 과거 기록이라 서버가 필요 없다.
         */
        val recentAverage: ReportData? = null,
        /** 위 평균에 실제로 들어간 측정 일수. 표본이 너무 적으면 비교를 보여주지 않는다. */
        val recentSampleCount: Int = 0,
        /**
         * 요일 패턴(평일/주말, 특정 요일) 판정에 쓰는 더 긴 기간(28일) 집계.
         * [recentAverage]는 7일이라 요일별 표본이 너무 적어 패턴을 잡기에는 짧다.
         */
        val monthlyPatternContext: ReportData? = null,
        /**
         * 월별 평균 점수/깊은잠 비율 추세(최근 6개월). "이번 달 vs 저번 달"을 넘어 "이 앱을
         * 쓰기 시작한 뒤로 실제로 나아지고 있는지"를 보여준다.
         */
        val longTermTrend: List<MonthlyTrendPoint> = emptyList(),
        val sleepAdvice: SleepAdviceUiState = SleepAdviceUiState.Idle,
        /** 고른 날 밤의 "깨운 원인 타임라인"(+ 소음 방어 실드가 막아 낸 횟수). 실측 기록일 때만. */
        val wakeTimeline: WakeCauseAnalyzer.Timeline? = null,
        /** 최근 기록으로 묶은 음원별 효과. 홈 화면 음악 추천에서 효과가 확인된 곡을 앞에 두는 데 쓴다. */
        val musicEffects: MusicEffectAnalyzer.Result? = null,
        /** 오늘 기준 최근 7일 수면 빚. 측정 기록이 없으면 null. */
        val sleepDebt: SleepDebtCalculator.Debt? = null,
        /**
         * 측정 기록이 없을 때(예시 리포트) 프리미엄 섹션에 채울 데모 결과. 실측일 때는 null.
         *
         * 실측용 필드(wakeTimeline, longTermTrend 등)에 넣지 않고 따로 두는 이유: 그 필드들을
         * 채우는 로더(loadInsights, loadLongTermTrend)가 예시 로딩과 동시에 돌기 때문에,
         * 늦게 끝난 쪽이 데모 값을 빈 값으로 덮어쓴다.
         */
        val previewDemo: PreviewDemo? = null,
    )

    /** 예시 리포트의 프리미엄 섹션용 데모 데이터. 전부 기기 안에서 데모 수면 데이터로 계산한다(LLM 호출 없음). */
    data class PreviewDemo(
        val wakeTimeline: WakeCauseAnalyzer.Timeline,
        /**
         * 규칙 엔진([com.soundsleeper.app.util.SleepAdviceAnalyzer])이 데모 밤에서 뽑은 판정.
         * 문구로 바꾸는 일(리소스 조회, suspend)은 화면이 한다 — ViewModel 에서 하면 그 사이
         * 사용자가 고른 다른 날짜를 늦게 끝난 예시 로딩이 덮어쓴다.
         */
        val adviceFindings: List<SleepAdviceAnalyzer.Finding>,
        val prevWeekData: ReportData,
        val monthData: ReportData,
        val prevMonthData: ReportData,
        val longTermTrend: List<MonthlyTrendPoint>,
    )

    /**
     * AI 수면 개선 조언의 표시 상태.
     *
     * Fallback 은 실패가 아니라 "규칙 엔진 문구를 쓰는 중"이라는 뜻이다. 판정 자체는 이미
     * 기기에서 끝나 있으므로 서버를 못 불러도 보여줄 내용은 있다. 조언 영역이 통째로
     * 사라지거나 무한 로딩에 머무는 상태는 만들지 않는다.
     */
    sealed interface SleepAdviceUiState {
        /** 아직 조언을 요청하지 않았다. */
        object Idle : SleepAdviceUiState
        /** 조언을 받는 중. */
        object Loading : SleepAdviceUiState
        /** 서버(LLM) 조언을 받았다. */
        data class Loaded(val text: String) : SleepAdviceUiState
        /** 서버를 못 써서 기기 규칙 문구를 보여준다. */
        /** [canRetry]가 false면(AI 조언 꺼짐) "기본 안내 · 다시 시도" 줄을 그리지 않는다. */
        data class Fallback(val text: String, val canRetry: Boolean = true) : SleepAdviceUiState
    }

    /** 리포트 화면이 그리는 하룻밤(또는 기간 평균) 데이터. */
    data class ReportData(
        val sessionId: String,
        val environmentHistory: List<EnvironmentFeature.Snapshot>,

        val bedTime: LocalDateTime,
        val wakeTime: LocalDateTime,
        val sleepLatencyMinutes: Double,
        val sleepScore: Int,

        val awakeMinutes: Double,
        val lightMinutes: Double,
        val deepMinutes: Double,
        val remMinutes: Double,
        val sleepMinutes: Double,
        val targetMinutes: Double,
        val stageTimeline: List<SleepStage>,
        val wakeCount: Int,

        val avgNoise: Float,
        val isNoiseDanger: Boolean,

        val dailyBedTimes: Map<LocalDate, LocalDateTime>,
        val dailyWakeTimes: Map<LocalDate, LocalDateTime>,
        val dailySleepMinutes: Map<LocalDate, Double>,
        val dailyScores: Map<LocalDate, Int>,
        val dailySleepLatencyMinutes: Map<LocalDate, Double>,
        val dailyWakeCounts: Map<LocalDate, Int>,

        val totalWakeCount: Int,

        val dailyAvgNoises: Map<LocalDate, Float>,
        val dailyDeepMinutes: Map<LocalDate, Double> = emptyMap(),
        /** 이 밤에 재생된 수면음악 이름(없으면 null). [com.soundsleeper.app.util.RecommendationFeedback] 참고. */
        val playedMusicName: String? = null,
    ) {
        val averageSleepMinutes: Int? get() {
            if (dailySleepMinutes.isEmpty()) return null
            return dailySleepMinutes.values.average().roundToInt()
        }
        /** 기간 내 일별 수면 지연(잠드는 데 걸린 시간, 분)의 평균. 기록이 없으면 null. */
        val averageLatencyMinutes: Double? get() {
            if (dailySleepLatencyMinutes.isEmpty()) return null
            return dailySleepLatencyMinutes.values.average()
        }

        /** 기간 내 일별 수면 점수의 평균. 기록이 없으면 null. */
        val averageScore: Int? get() {
            if (dailyScores.isEmpty()) return null
            return dailyScores.values.average().toInt()
        }

        /**
         * 기간 내 일별 "침대에 누워있던 시간"(기상-취침, 분)의 평균.
         *
         * 🎨 UI/UX 개편: "침대에 누워있던 시간" 지표 추가. 실제로 잠든 시간([sleepMinutes])과는
         * 다르다 — 잠드는 데 걸린 시간([sleepLatencyMinutes])과 밤중에 깬 시간이 포함된다.
         * bedTime/wakeTime 은 이미 올바른 날짜가 박힌 LocalDateTime 이라, 자정을 넘겨도
         * Instant 로 바꿔 빼기만 하면 보정 없이 맞는 경과 시간이 나온다.
         */
        /**
         * 취침 시각이 평소보다 늦었던 날과 제때였던 날을 나눠, 깊은 잠 비율이 실제로
         * 다른지를 본다(%p, 양수면 "늦게 잘수록 깊은 잠이 줄었다"는 뜻).
         *
         * 경쟁 앱 다수는 취침 시각과 수면단계 구성을 각각 보여주기만 하고 둘을 연결해
         * 설명하지 않는다 — 이미 따로 쌓고 있는 두 지표([dailyBedTimes], [dailyDeepMinutes])를
         * median-split 으로 묶어 "그래서 어떻다는 건지"까지 짚어 준다. 표본이 적으면
         * (늦은 날/제때인 날 중 하나라도 [MIN_CORRELATION_SAMPLES] 미만) null.
         */
        val lateBedtimeDeepSleepRatioDeltaPp: Double? get() {
            val dates = dailyBedTimes.keys
                .intersect(dailyDeepMinutes.keys)
                .intersect(dailySleepMinutes.keys)
                .filter { (dailySleepMinutes[it] ?: 0.0) > 0.0 }
            if (dates.size < MIN_CORRELATION_SAMPLES * 2) return null

            // 자정을 넘긴 취침은 "하루의 이른 시각"이 아니라 "그 밤의 늦은 시각"이다 —
            // 00~11시대는 +24시간을 더해 전날 저녁~새벽을 하나의 축으로 이어 비교한다.
            fun bedMinutesIntoNight(date: LocalDate): Int {
                val bed = dailyBedTimes[date]!!
                return bed.hour * 60 + bed.minute + if (bed.hour < 12) 24 * 60 else 0
            }
            val sorted = dates.sortedBy(::bedMinutesIntoNight)
            val median = bedMinutesIntoNight(sorted[sorted.size / 2])
            val lateDates = dates.filter { bedMinutesIntoNight(it) > median }
            val earlyDates = dates.filter { bedMinutesIntoNight(it) <= median }
            if (lateDates.size < MIN_CORRELATION_SAMPLES || earlyDates.size < MIN_CORRELATION_SAMPLES) return null

            /** 주어진 날짜들의 평균 깊은 잠 비율(%). */
            fun avgDeepRatioPercent(ds: List<LocalDate>) = ds.map { date ->
                (dailyDeepMinutes[date] ?: 0.0) / (dailySleepMinutes[date] ?: 1.0) * 100
            }.average()

            return avgDeepRatioPercent(earlyDates) - avgDeepRatioPercent(lateDates)
        }
    }

    /** [State.longTermTrend]의 한 달치 요약. */
    data class MonthlyTrendPoint(
        val month: LocalDate,
        val averageScore: Int,
        val averageDeepRatioPercent: Double,
        val sessionCount: Int,
    )

    /** 리포트 화면의 사용자 동작. */
    sealed class Intent {
        /** 달력에서 날짜를 골랐다. */
        data class SelectDate(val date: LocalDate) : Intent()
        /** 이전 날·주·달로 이동한다([unit] 단위). */
        data class PrevClicked(/*val date: LocalDate, */val unit: DateTimeUnit.DateBased) : Intent()
        /** 다음 날·주·달로 이동한다([unit] 단위). */
        data class NextClicked(/*val date: LocalDate, */val unit: DateTimeUnit.DateBased) : Intent()
        /** 삭제 버튼을 눌렀다(확인 대화상자를 띄운다). */
        data class DeleteReport(val sessionId: String) : Intent()
        /** 삭제를 확인했다(로컬·서버에서 지운다). */
        data class ConfirmDelete(val sessionId: String) : Intent()
        /** 삭제 확인 대화상자를 닫았다. */
        object DismissDeleteDialog : Intent()
        /** 달력을 월간으로 펼치거나 주간으로 접는다. */
        data class ToggleCalendar(val isExpanded: Boolean) : Intent()
    }
}
