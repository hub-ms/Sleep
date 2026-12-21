
package com.somniwave.app.ui.report

import kotlinx.datetime.daysUntil
import com.somniwave.app.domain.insight.SleepDebtCalculator
import com.somniwave.app.domain.insight.WakeCauseAnalyzer
import com.somniwave.app.ui.common.AppScopedScreenModel
import com.somniwave.app.domain.model.SleepSession
import com.somniwave.app.domain.model.User
import com.somniwave.app.util.NoiseLevel
import com.somniwave.app.util.SleepAdviceAnalyzer
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.advice_recent_summary
import com.somniwave.app.resources.advice_recent_score_up
import com.somniwave.app.resources.advice_recent_score_down
import com.somniwave.app.resources.advice_recent_score_same
import com.somniwave.app.resources.advice_recent_wake_fewer
import com.somniwave.app.resources.advice_recent_wake_more
import com.somniwave.app.resources.advice_recent_wake_same
import com.somniwave.app.util.RecentNightsSummary
import org.jetbrains.compose.resources.getString
import com.somniwave.app.domain.repository.AuthRepository
import com.somniwave.app.domain.repository.BillingRepository
import com.somniwave.app.domain.repository.SleepSessionRepository
import com.somniwave.app.domain.premium.PremiumGate
import com.somniwave.app.ui.auth.AuthContract
import com.somniwave.app.util.IdGenerator.generateSessionId
import com.somniwave.app.util.PreferencesKeys
import com.somniwave.app.util.SleepSessionUtil.toReportData
import kotlin.math.roundToInt
import com.somniwave.app.util.SleepSessionUtil.sleepScore
import com.somniwave.app.util.SleepSessionUtil.asleepMinutes
import com.somniwave.app.util.SleepSessionUtil.longestPerDay
import com.russhwolf.settings.ObservableSettings
import io.github.aakira.napier.Napier
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Instant
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.todayIn
import kotlin.collections.emptyList
import kotlin.time.Duration.Companion.milliseconds
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

/**
 * 리포트 화면(수면 사이클의 마지막 화면)의 ViewModel. 측정이 끝나면 [loadSession]으로
 * 그 세션을 바로 열거나, 일반 진입 시 [refreshToLatestSession]으로 최신 세션을 불러오며,
 * 날짜 이동/삭제/수면 개선 조언 등 리포트 화면의 모든 상호작용을 처리한다.
 */
@ExperimentalTime
class ReportViewModel(
    private val sleepSessionRepository: SleepSessionRepository,
    private val authRepository: AuthRepository,
    private val billingRepository: BillingRepository,
    private val premiumGate: PremiumGate,
    private val settings: ObservableSettings,
)  : AppScopedScreenModel() {
    /**
     * 온보딩 설문 답변(저장만 되고 읽히지 않던 값, [PreferencesKeys.Onboarding])을 데모 리포트
     * 수면 프로필 가중치로 변환한다. 설문을 건너뛴 사용자는 답이 없어 neutral(기본값)이 된다.
     */
    private val demoProfileBias: DemoProfileBias by lazy {
        val answers = listOf("sleep_concern", "sleep_goal", "desired_change", "pre_sleep_behavior").associateWith { key ->
            settings.getStringOrNull(PreferencesKeys.Onboarding.surveyAnswerKey(key))
                ?.split(",")
                ?.filter { it.isNotBlank() }
                ?.toSet()
                .orEmpty()
        }
        DemoReportFactory.resolveProfileBias(answers)
    }
    private val initialDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
    private val _state = MutableStateFlow(
        ReportContract.State(
            reportData = DemoReportFactory.createPreviewData(0L, initialDate),
            weeklyChartData = DemoReportFactory.createPreviewData(0L, initialDate),
            sleepGoalMinutes = settings.getStringOrNull(PreferencesKeys.Onboarding.TARGET_SLEEP_MINUTES)
                ?.toIntOrNull()?.takeIf { it in 240..720 }
                ?: SleepDebtCalculator.targetMinutesFromSurvey(
                    settings.getStringOrNull(PreferencesKeys.Onboarding.surveyAnswerKey("sleep_goal"))
                        ?.split(",")?.firstOrNull { it.isNotBlank() }
                ),
            surveyConcerns = (
                settings.getStringOrNull(PreferencesKeys.Onboarding.surveyAnswerKey("sleep_concern"))
                    ?.split(",")?.filter { it.isNotBlank() }.orEmpty() +
                settings.getStringOrNull(PreferencesKeys.Onboarding.surveyAnswerKey("pre_sleep_behavior"))
                    ?.split(",")?.filter { it.isNotBlank() }.orEmpty()
            ),
            surveyDesiredChange = settings.getStringOrNull(PreferencesKeys.Onboarding.surveyAnswerKey("desired_change"))
                ?.split(",")?.firstOrNull { it.isNotBlank() },
        )
    )
    val state = _state.asStateFlow()

    private val _authState = MutableStateFlow(AuthContract.State())

    private val currentUser: User?
        get() = _authState.value.user

    private val _intentChannel = Channel<ReportContract.Intent>(Channel.BUFFERED)

    private var reportLoadRevision: Long = 0L

    /** Intent 처리 루프를 걸고, 현재 사용자 정보를 읽은 뒤 최신 세션으로 초기 데이터를 불러온다. */
    init {
        // 🐛 버그 수정: 인텐트 수집 루프가 바깥 코루틴의 자식으로 떠 있어서, 바깥쪽의
        // authRepository.getUser()/refreshToLatestSession()이 예외를 던지면(런타임 핸들러가
        // 없는 SupervisorJob이라) 이미 떠 있던 인텐트 수집 자식까지 함께 취소됐다. 인텐트
        // 수집은 독립된 최상위 코루틴으로 분리해 항상 동작하게 하고, 초기 로드 실패는
        // 로그만 남기고 넘어간다.
        modelScope.launch {
            _intentChannel.receiveAsFlow().collect { processIntent(it) }
        }
        modelScope.launch {
            runCatching {
                val user = authRepository.getUser()
                user?.let { actualUser ->
                    _authState.update { it.copy(user = actualUser) }
                }
            }.onFailure { Napier.e("리포트 화면 사용자 정보 로드 실패", it) }

            // 최초 진입 시 가장 최신 세션의 날짜로 이동해서 데이터를 불러옵니다.
            runCatching { refreshToLatestSession() }
                .onFailure { Napier.e("리포트 화면 최신 세션 로드 실패", it) }
        }
    }

    /** 화면에서 올라오는 Intent를 채널에 넣는다(실제 처리는 [processIntent]가 순차적으로 담당). */
    fun sendIntent(intent: ReportContract.Intent) {
        modelScope.launch {
            _intentChannel.send(intent)
        }
    }

    // 🐛 버그 수정 (수면 종료 후 리포트 화면에 새 데이터가 바로 안 뜨던 문제):
    // ReportViewModel은 화면을 벗어났다가 다시 돌아와도(예: 홈 -> 측정 종료 -> 리포트) 보통 재생성되지 않고
    // 계속 살아있는 ScreenModel입니다. 그런데 최신 세션 조회는 기존에 init{} 블록 안에서 딱 한 번만
    // 실행됐기 때문에, 측정이 끝난 직후 리포트 화면으로 이동해도 방금 저장된 새 세션이 반영되지 않고
    // 이전에 로드했던(오래된) 상태가 계속 보였습니다. 앱을 완전히 종료했다가 재실행해야만 ViewModel이
    // 새로 생성되면서 init{}이 다시 실행되어 최신 세션이 보였던 것이 원인입니다.
    //
    // 해결: 최신 세션을 조회해서 그 날짜로 데이터를 불러오는 로직을 재사용 가능한 함수로 분리했습니다.
    // 리포트 화면이 다시 화면에 나타날 때마다(onResume 시점) 이 함수를 호출해주면 됩니다. 예)
    //
    //   val screenModel = rememberScreenModel { ReportViewModel(...) }
    //   LaunchedEffect(Unit) { screenModel.refreshToLatestSession() }
    //
    // LaunchedEffect(Unit)은 이 Screen의 Content()가 컴포지션에 새로 들어올 때마다(= 화면에 다시
    // 진입할 때마다) 실행되므로, 수면 측정을 마치고 리포트 화면으로 넘어오는 순간 항상 최신 세션을
    // 다시 조회하게 되어 즉시 반영됩니다.
    private fun currentSleepGoalMinutes(): Int =
        settings.getStringOrNull(PreferencesKeys.Onboarding.TARGET_SLEEP_MINUTES)
            ?.toIntOrNull()?.takeIf { it in 240..720 }
            ?: SleepDebtCalculator.targetMinutesFromSurvey(
                settings.getStringOrNull(PreferencesKeys.Onboarding.surveyAnswerKey("sleep_goal"))
                    ?.split(",")?.firstOrNull { it.isNotBlank() }
            )

    fun refreshToLatestSession() {
        refreshPremiumStatus()
        modelScope.launch {
            _state.update { it.copy(sleepGoalMinutes = currentSleepGoalMinutes()) }
            val latestSession = sleepSessionRepository.getLatestSession()
            // 이 조회 결과의 null 여부가 곧 "한 번이라도 측정한 적이 있는가"다. 예전에는 날짜만 쓰고
            // 버렸는데, 리포트가 데모 데이터인지 알리려면 이 사실이 화면까지 가야 한다.
            // 🐛 버그 수정: loadSession()이 세션을 못 찾아 sessionUnavailable=true를 세운 뒤 이
            // 함수로 넘어오는데, 여기서 이 플래그를 초기화하지 않아 ReportViewModel이 DI
            // 싱글톤이라 리포트 화면을 벗어났다 돌아와도("측정 시간이 짧아..." 문구가) 계속
            // 남아 있었다. 매번 새로 평가하도록 초기화한다.
            _state.update {
                it.copy(hasAnySession = latestSession != null, sessionUnavailable = false)
            }
            val latestDate = latestSession?.date ?: Clock.System.todayIn(TimeZone.currentSystemDefault())
            loadData(latestDate)
        }
    }

    // 측정을 막 끝내고 넘어온 경우에는 "지금 가장 최근 세션"을 추측하지 말고, 방금 끝난 세션을
    // ID로 직접 연다. 예전에는 HomeScreen이 sessionId를 인자로 받고도 쓰지 않아서 항상
    // refreshToLatestSession()으로 떨어졌는데, 저장 커밋이 늦으면 조회가 비어 미리보기가 떴다.
    //
    // 저장은 finish()가 fire-and-forget으로 띄우는 서비스에서 일어나므로 화면 진입 시점에
    // 아직 커밋 전일 수 있다. 짧게 재시도해서 그 레이스를 흡수하고, 그래도 없으면 그때
    // 기존 경로로 물러난다.
    fun loadSession(sessionId: String) {
        refreshPremiumStatus()
        modelScope.launch {
            // 기다리는 동안에는 미리보기 상태를 확정하지 않는다. 예전에는 재시도 예산이 1초뿐이라
            // 분석이 끝나기 전에 hasAnySession=false 가 박히고 데모 리포트가 떠버렸는데, 세션
            // 테이블을 Flow 로 보고 있지 않아서 뒤늦게 저장이 끝나도 다시 조회하지 않았다.
            _state.update { it.copy(isAwaitingSession = true, sessionUnavailable = false) }

            var session = sleepSessionRepository.getSessionById(sessionId)
            Napier.d("sessionId=${sessionId}, session=$session")
            var attempt = 0
            while (session == null && attempt < SESSION_LOOKUP_RETRIES) {
                delay(SESSION_LOOKUP_RETRY_DELAY_MS.milliseconds)
                session = sleepSessionRepository.getSessionById(sessionId)
                attempt++
            }

            QaLog.log(
                QaEvent.REPORT_LOAD, "step" to "open_session", "sessionId" to sessionId,
                "found" to (session != null), "retries" to attempt,
            )
            if (session == null) {
                Napier.w("세션($sessionId)을 찾지 못해 최신 세션으로 대체합니다.")
                _state.update { it.copy(isAwaitingSession = false, sessionUnavailable = true) }
                refreshToLatestSession()
                return@launch
            }

            _state.update {
                it.copy(hasAnySession = true, isAwaitingSession = false, sessionUnavailable = false)
            }
            loadData(session.date)
        }
    }

    /**
     * 리포트 화면에 진입할 때마다 서버의 구독 상태를 다시 물어 로컬 캐시(isPremium)를 갱신한다.
     * 캐시된 로컬 값만 믿으면, 프리미엄으로 측정을 시작했다가 자는 동안 구독이 만료돼도
     * 아침에 리포트를 볼 때까지 여전히 프리미엄으로 보인다. 실패해도 조용히 넘어간다 —
     * 네트워크가 없으면 기존 캐시 값을 그대로 쓰는 것이 리포트를 못 보여주는 것보다 낫다.
     * 성공하면 userCacheManager가 로컬 유저 행을 갱신하고, 그 행을 보고 있는
     * AuthViewModel.observeAuthStatus()가 반응해 화면의 isUserPremium이 자동으로 따라간다.
     */
    private fun refreshPremiumStatus() {
        modelScope.launch {
            billingRepository.getSubscriptionStatus()
                .onFailure { Napier.w("리포트 진입 시 구독 상태 갱신 실패: ${it.message}") }
        }
    }

    /** [sendIntent]로 들어온 리포트 화면 Intent(날짜 선택, 캘린더 토글, 이동, 삭제)를 분기 처리한다. */
    private suspend fun processIntent(intent: ReportContract.Intent) {
        when (intent) {
            is ReportContract.Intent.SelectDate -> {
                loadData(intent.date)
            }
            is ReportContract.Intent.LoadEarlyBird -> {
                val offer = billingRepository.getEarlyBird(intent.isGuest)
                    .onFailure { Napier.w("리포트 얼리버드 조회 실패: ${it.message}") }
                    .getOrNull()
                _state.update { it.copy(earlyBird = offer) }
            }
            is ReportContract.Intent.ToggleCalendar -> {
                _state.update { it.copy(isCalendarExpanded = intent.isExpanded) }
            }
            is ReportContract.Intent.PrevClicked -> handleNavigation(isNext = false, unit = intent.unit)
            is ReportContract.Intent.NextClicked -> handleNavigation(isNext = true, unit = intent.unit)
            is ReportContract.Intent.DeleteReport -> {
                _state.update { it.copy(showDeleteDialog = true, pendingDeleteSessionId = intent.sessionId) }
            }
            is ReportContract.Intent.ConfirmDelete -> {
                // 삭제 버튼은 날짜별 리포트에서 노출되므로 같은 날짜에 세션이 여러 개 있으면
                // 선택된 대표 세션 하나가 아니라 해당 날짜의 모든 세션을 삭제한다.
                val deletedDate = _state.value.date
                val sessionsOnDate = sleepSessionRepository.getSessionByDateRange(
                    fromEpochMs = deletedDate,
                    toEpochMs = deletedDate,
                )
                val sessionIds = (sessionsOnDate.map { it.sessionId } + intent.sessionId).distinct()
                sessionIds.forEach { sessionId ->
                    sleepSessionRepository.deleteSession(sessionId = sessionId)
                }

                // 삭제한 날짜보다 이전인 기록 중 가장 가까운 날짜로 리포트를 이동한다.
                // 이전 기록이 하나도 없으면 삭제한 날짜를 다시 로드해 빈 날짜/미리보기 상태를 표시한다.
                val previousSession = if (deletedDate > LocalDate(1900, 1, 1)) {
                    sleepSessionRepository.getSessionByDateRange(
                        fromEpochMs = LocalDate(1900, 1, 1),
                        toEpochMs = deletedDate.minus(1, DateTimeUnit.DAY),
                    ).maxByOrNull { it.date }
                } else {
                    null
                }

                val stillHasSession = sleepSessionRepository.getLatestSession() != null
                _state.update {
                    it.copy(
                        showDeleteDialog = false,
                        pendingDeleteSessionId = null,
                        hasAnySession = stillHasSession,
                    )
                }
                loadData(previousSession?.date ?: deletedDate)
            }
            is ReportContract.Intent.DismissDeleteDialog -> {
                _state.update { it.copy(showDeleteDialog = false, pendingDeleteSessionId = null) }
            }
        }
    }

    /** 이전·다음 버튼으로 날짜를 [unit]만큼 옮기고 그 날짜의 리포트를 불러온다. */
    private fun handleNavigation(isNext: Boolean, unit: DateTimeUnit.DateBased) {
        // 월 단위 이동은 화면에 보이는 달력 격자와 1:1로 맞춰 날짜 연산으로 처리한다.
        // 공용 상태(isCalendarExpanded) 대신 전달받은 unit 을 보는 이유는, 홈 화면 달력이
        // 공용 플래그를 켜지 않은 채 항상 월간으로 표시되기 때문이다. 플래그를 기준으로 삼으면
        // 홈에서 "1달 전"을 눌렀는데 실제로는 기록이 있는 가장 가까운 날로 점프해 버린다.
        if (_state.value.isPreview || unit is DateTimeUnit.MonthBased) {
            val current = _state.value.date
            val moved = if (isNext) current.plus(1, unit) else current.minus(1, unit)
            // 미래(내일 이후)로는 가지 않는다. 다음 달로 넘어가도 오늘을 넘지 않게 자른다.
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            val newDate = if (moved > today) today else moved
            if (newDate == current) return
            loadData(newDate)
        } else {
            modelScope.launch {
                val currentDate = _state.value.date
                val targetDate = if (isNext) {
                    sleepSessionRepository.getSessionByDateRange(
                        currentDate.plus(1, DateTimeUnit.DAY),
                        LocalDate(2100, 12, 31)
                    ).minByOrNull { it.date }?.date
                } else {
                    sleepSessionRepository.getSessionByDateRange(
                        LocalDate(1900, 1, 1),
                        currentDate.minus(1, DateTimeUnit.DAY)
                    ).maxByOrNull { it.date }?.date
                }

                if (targetDate != null) {
                    loadData(targetDate)
                }
            }
        }
    }

    /**
     * 선택된 날짜의 리포트를 구성하는 핵심 함수. 그 날의 세션, 전날 데이터, 이번 주/저번 주
     * 주간 집계를 모두 모아 state에 반영한다. 해당 월에 세션이 전혀 없으면 [loadPreviewReport]로
     * 데모 데이터를 보여준다.
     */
    private fun loadData(date: LocalDate) {
        val revision = ++reportLoadRevision
        loadInsights(date, revision)
        loadRecentAverage(date, revision)
        loadMonthlyPatternContext(date, revision)
        modelScope.launch {
            _state.update { it.copy(date = date) }

            val (monthSessionsMap, sessionDates) = getMonthSessionsAndDates(date)
            if (revision != reportLoadRevision) return@launch

            if (monthSessionsMap.isEmpty()) {
                QaLog.log(QaEvent.REPORT_LOAD, "step" to "load", "date" to date, "monthSessions" to 0, "state" to "preview_demo")
                if (revision == reportLoadRevision) loadPreviewReport(date)
                return@launch
            }

            val prevDate = date.minus(1, DateTimeUnit.DAY)
            val prevSession = longestSessionOn(prevDate)
            if (revision != reportLoadRevision) return@launch
            val prevDayData = prevSession?.toReportData()

            val monday = date.minus((date.dayOfWeek.isoDayNumber - 1).toLong(), DateTimeUnit.DAY)
            val prevMonday = monday.minus(7, DateTimeUnit.DAY)

            val (currentWeekData, curSessions) = loadPeriodReportData(monday, 7)
            if (revision != reportLoadRevision) return@launch
            val (prevWeekData, prevSessions) = loadPeriodReportData(prevMonday, 7)
            if (revision != reportLoadRevision) return@launch

            val finalCurrentWeekData = if (curSessions.isEmpty()) null else currentWeekData
            val finalPrevWeekData = if (prevSessions.isEmpty()) null else prevWeekData

            // 🎨 UI/UX 개편: "캘린더 확장 시 월간 요약 + 전월 비교" — 캘린더가 펼쳐 보여주는
            // 달(= 선택한 날짜가 속한 달)의 평균과, 바로 전달의 평균을 같은 방식(loadPeriodReportData)으로 구한다.
            val firstDayOfMonth = LocalDate(date.year, date.month, 1)
            val daysInMonth = firstDayOfMonth.plus(1, DateTimeUnit.MONTH)
                .minus(1, DateTimeUnit.DAY).day
            val firstDayOfPrevMonth = firstDayOfMonth.minus(1, DateTimeUnit.MONTH)
            val daysInPrevMonth = firstDayOfMonth.minus(1, DateTimeUnit.DAY).day

            val (currentMonthData, curMonthSessions) = loadPeriodReportData(firstDayOfMonth, daysInMonth)
            if (revision != reportLoadRevision) return@launch
            val (prevMonthData, prevMonthSessions) = loadPeriodReportData(firstDayOfPrevMonth, daysInPrevMonth)
            if (revision != reportLoadRevision) return@launch

            val finalCurrentMonthData = if (curMonthSessions.isEmpty()) null else currentMonthData
            val finalPrevMonthData = if (prevMonthSessions.isEmpty()) null else prevMonthData

            val session = monthSessionsMap[date]
            val dayData = session?.toReportData()
            val monthScores = monthSessionsMap.mapValues { (_, s) -> s.sleepScore }
            QaLog.log(
                QaEvent.REPORT_LOAD, "step" to "load", "date" to date,
                "state" to if (session == null) "no_session_for_day" else "day_report",
                "sessionId" to session?.sessionId,
                "sleepMin" to session?.let { (it.duration.lightMinutes + it.duration.deepMinutes + it.duration.remMinutes).toInt() },
                "efficiency" to session?.sleepEfficiency,
                "weekStart" to monday, "weekSessions" to curSessions.size, "prevWeekSessions" to prevSessions.size,
                "month" to "${date.year}-${date.month.ordinal + 1}", "monthSessions" to curMonthSessions.size,
                "prevMonthSessions" to prevMonthSessions.size, "markedDates" to sessionDates.size,
            )

            if (session == null) {
                _state.update {
                    it.copy(
                        date = date,
                        reportData = null,
                        weeklyChartData = finalCurrentWeekData,
                        prevWeeklyChartData = finalPrevWeekData,
                        prevDayReportData = prevDayData,
                        monthlyChartData = finalCurrentMonthData,
                        prevMonthlyChartData = finalPrevMonthData,
                        isPreview = false,
                        previewDemo = null,
                        sessionDates = sessionDates
                    )
                }
            } else {
                val bedTime = date.atTime(
                    dayData?.bedTime?.hour ?: DEFAULT_BED_HOUR,
                    dayData?.bedTime?.minute ?: DEFAULT_BED_MINUTE,
                )
                val totalMin = session.duration.awakeMinutes + session.duration.lightMinutes +
                        session.duration.deepMinutes + session.duration.remMinutes
                val tz = TimeZone.currentSystemDefault()
                val calculatedWakeTime = bedTime
                    .toInstant(tz)
                    .plus(totalMin.toLong(), DateTimeUnit.MINUTE)
                    .toLocalDateTime(tz)
                val wakeTime = session.smartWake?.firedAtMillis
                    ?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(tz) }
                    ?: calculatedWakeTime
                val sleepMinutes = session.duration.lightMinutes + session.duration.deepMinutes + session.duration.remMinutes


                _state.update {
                    it.copy(
                        date = date,
                        reportData = session.toReportData().copy(
                            wakeTime = wakeTime,
                            dailyBedTimes = mapOf(date to bedTime),
                            dailyWakeTimes = mapOf(date to wakeTime),
                            dailySleepMinutes = mapOf(date to sleepMinutes),
                            dailyScores = monthScores + mapOf(date to session.sleepScore),
                            dailySleepLatencyMinutes = mapOf(date to session.duration.sleepLatencyMinutes),
                            dailyAvgNoises = mapOf(date to session.environment.stats.noise.avg),
                        ),
                        weeklyChartData = finalCurrentWeekData ?: session.toReportData(),
                        prevWeeklyChartData = finalPrevWeekData,
                        prevDayReportData = prevDayData,
                        monthlyChartData = finalCurrentMonthData,
                        prevMonthlyChartData = finalPrevMonthData,
                        isPreview = false,
                        previewDemo = null,
                        sessionDates = sessionDates
                    )
                }
            }
        }
    }
    /** 실제 세션이 없는 사용자/기간을 위해 [DemoReportFactory]로 데모 리포트 데이터를 만들어 보여준다. */
    private fun loadPreviewReport(date: LocalDate) {
        val userId = currentUser?.userId ?: 0L
        val firstDayOfMonth = LocalDate(date.year, date.month, 1)

        val extendedStartDate = firstDayOfMonth.minus(1, DateTimeUnit.MONTH)
        val targetMonthDates = (0 until 90).map { offset ->
            extendedStartDate.plus(offset, DateTimeUnit.DAY)
        }

        val rangePreviewReport = DemoReportFactory.createRangePreviewData(
            userId = userId,
            dates = targetMonthDates,
            bias = demoProfileBias,
        )

        val selectedDayReport = DemoReportFactory.createPreviewData(
            userId,
            date,
            targetMinutes = demoProfileBias.targetMinutes,
            bias = demoProfileBias,
        )
        val finalPreviewReport = selectedDayReport.copy(
            dailyBedTimes = rangePreviewReport.dailyBedTimes,
            dailyWakeTimes = rangePreviewReport.dailyWakeTimes,
            dailySleepMinutes = rangePreviewReport.dailySleepMinutes,
            dailyScores = rangePreviewReport.dailyScores,
            dailySleepLatencyMinutes = rangePreviewReport.dailySleepLatencyMinutes,
            dailyAvgNoises = rangePreviewReport.dailyAvgNoises
        )

        val monday = date.minus((date.dayOfWeek.isoDayNumber - 1).toLong(), DateTimeUnit.DAY)
        val targetWeekDates = (0 until 7).map { monday.plus(it, DateTimeUnit.DAY) }
        val previewWeekData = DemoReportFactory.createRangePreviewData(userId, targetWeekDates, bias = demoProfileBias)

        val previewDemo = buildPreviewDemo(userId, date, monday, finalPreviewReport)

        _state.update {
            it.copy(
                date = date,
                reportData = finalPreviewReport,
                weeklyChartData = previewWeekData,
                isPreview = true,
                sessionDates = targetMonthDates.toSet(),
                previewDemo = previewDemo,
            )
        }
    }
    /**
     * 예시 리포트의 프리미엄 섹션(깬 원인, AI 조언, 비교 분석, 장기 추세)에 채울 데모 결과를 만든다.
     *
     * 프리미엄 사용자는 측정 전에도 이 섹션들이 어떻게 생겼는지 볼 수 있고, 무료 사용자는 같은 내용을
     * 블러 잠금 카드 너머로 본다. 실제 분석기(WakeCauseAnalyzer, SleepAdviceAnalyzer)를 데모 밤에
     * 그대로 돌리므로 실측과 같은 모양이 나온다. 조언은 기기 규칙 판정만 쓰고 서버(LLM)는 부르지 않는다.
     * 전부 동기 계산이라 예시 로딩의 상태 반영 순서가 예전과 같다(늦게 끝나 새 선택을 덮어쓰는 일이 없다).
     */
    private fun buildPreviewDemo(
        userId: Long,
        date: LocalDate,
        monday: LocalDate,
        night: ReportContract.ReportData,
    ): ReportContract.PreviewDemo {
        fun range(start: LocalDate, days: Int) = (0 until days).map { start.plus(it, DateTimeUnit.DAY) }

        val prevMonday = monday.minus(7, DateTimeUnit.DAY)
        val monthStart = LocalDate(date.year, date.month, 1)
        val prevMonthStart = monthStart.minus(1, DateTimeUnit.MONTH)
        fun daysIn(start: LocalDate) = start.daysUntil(start.plus(1, DateTimeUnit.MONTH))

        return ReportContract.PreviewDemo(
            wakeTimeline = buildPreviewWakeTimeline(night),
            adviceFindings = SleepAdviceAnalyzer.analyze(data = night),
            prevWeekData = DemoReportFactory.createRangePreviewData(userId, range(prevMonday, 7), bias = demoProfileBias),
            monthData = DemoReportFactory.createRangePreviewData(userId, range(monthStart, daysIn(monthStart)), bias = demoProfileBias),
            prevMonthData = DemoReportFactory.createRangePreviewData(userId, range(prevMonthStart, daysIn(prevMonthStart)), bias = demoProfileBias),
        )
    }

    /**
     * 예시 리포트의 깬 순간. 예전에는 4개가 안 되면 단계 그래프에 없는 "1분 깸"을 지어내 채워,
     * 그래프와 타임라인이 서로 맞지 않았다. 이제는 예시 단계에서 실제로 계산한 결과만 보여 준다.
     */
    private fun buildPreviewWakeTimeline(
        night: ReportContract.ReportData,
    ): WakeCauseAnalyzer.Timeline =
        WakeCauseAnalyzer.analyze(night)

    /** 그날 세션 중 잠든 시간이 가장 긴 것(하루에 여러 번 측정했을 때 리포트 대표 세션). 범위 조회는 양 끝 포함. */
    private suspend fun longestSessionOn(date: LocalDate): SleepSession? =
        sleepSessionRepository.getSessionByDateRange(date, date).longestPerDay().firstOrNull { it.date == date }

    /**
     * 캘린더 표시 범위(선택한 달과 앞·뒤 한 달)의 세션들을 날짜별 맵과 "세션이 있는 날짜" 집합으로 가져온다.
     *
     * 이전에는 선택한 달의 1일에서 15일만 빼서 조회했다. 그래서 예를 들어 2월 리포트를 보고 있을 때
     * 1월 1~16일 기록은 sessionDates에 포함되지 않았고, 이전 달 화살표가 비활성화되거나 해당 날짜가
     * 선택 불가능한 것처럼 보였다. 인접 월 전체를 조회해 월 이동과 달력 날짜 선택이 일치하도록 한다.
     */
    private suspend fun getMonthSessionsAndDates(date: LocalDate): Pair<Map<LocalDate, SleepSession>, Set<LocalDate>> {
        val monthStart = LocalDate(date.year, date.month, 1)
        val firstDay = monthStart.minus(1, DateTimeUnit.MONTH)
        val lastDay = monthStart.plus(2, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)

        val sessions = sleepSessionRepository.getSessionByDateRange(firstDay, lastDay)

        val sessionsMap = sessions.longestPerDay().associateBy { it.date }
        val sessionDates = sessionsMap.keys

        return Pair(sessionsMap, sessionDates)
    }

    /**
     * "나의 최근 수면과 비교"에 쓸 최근 평균을 채운다.
     *
     * 집계를 새로 짜지 않고 주간 카드가 이미 쓰는 loadPeriodReportData 를 그대로 재사용한다.
     * 같은 계산을 두 벌 두면 한쪽만 고쳐져 값이 어긋나기 쉽다.
     */
    private fun loadRecentAverage(date: LocalDate, revision: Long) {
        modelScope.launch {
            val start = date.minus(RECENT_AVERAGE_DAYS, DateTimeUnit.DAY)
            val (average, sessions) = loadPeriodReportData(start, RECENT_AVERAGE_DAYS)
            if (revision != reportLoadRevision) return@launch
            _state.update {
                it.copy(
                    recentAverage = if (sessions.isEmpty()) null else average,
                    recentSampleCount = sessions.size
                )
            }
        }
    }

    /**
     * 요일 패턴(평일/주말, 특정 요일) 판정에 쓸 더 긴 기간 집계를 채운다.
     * [loadRecentAverage]의 7일 창은 요일별 표본이 너무 적어 패턴을 잡기 어렵다.
     */
    private fun loadMonthlyPatternContext(date: LocalDate, revision: Long) {
        modelScope.launch {
            val start = date.minus(MONTHLY_PATTERN_DAYS, DateTimeUnit.DAY)
            val (context, sessions) = loadPeriodReportData(start, MONTHLY_PATTERN_DAYS)
            if (revision != reportLoadRevision) return@launch
            _state.update {
                it.copy(monthlyPatternContext = if (sessions.isEmpty()) null else context)
            }
        }
    }

    /**
     * 리포트에 쓰는 인사이트 두 가지를 만든다.
     * - 깨운 원인 타임라인: 고른 날 세션의 각성과 그 직전 소음.
     * 실패해도 리포트 본문에는 영향을 주지 않는다(인사이트 카드만 비어 보인다).
     */
    private fun loadInsights(date: LocalDate, revision: Long) {
        modelScope.launch {
            runCatching {
                val session = longestSessionOn(date)
                if (revision != reportLoadRevision) return@launch
                val timeline = session?.let { WakeCauseAnalyzer.analyze(it.toReportData()) }
                if (revision != reportLoadRevision) return@launch

                _state.update { it.copy(wakeTimeline = timeline) }
            }.onFailure { Napier.w("인사이트 계산 실패: ${it.message}") }
        }
    }

    /**
     * 수면 개선 조언을 채운다. 기기 규칙 엔진([SleepAdviceAnalyzer]) 판정 문구를 그대로 쓰며
     * 서버를 부르지 않는다(2026-11-30: AI 조언을 규칙 기반 조언으로 대체).
     *
     * 프리미엄이 아니면 계산하지 않는다. 화면에서는 잠금 카드로 가린다.
     */
    fun loadSleepAdvice() {
        val currentState = _state.value
        val data = currentState.reportData
        if (!premiumGate.isPremium.value || data == null || currentState.isPreview) {
            _state.update { it.copy(sleepAdvice = ReportContract.SleepAdviceUiState.Idle) }
            return
        }

        modelScope.launch {
            // 어제 가장 심각했던 문제가 오늘은 어땠는지 짚으려면 어제 데이터를 같은 함수로
            // 다시 돌려야 한다 — 저장해 둔 적이 없으니 그때그때 다시 계산한다.
            val yesterdayFindings = currentState.prevDayReportData?.let { SleepAdviceAnalyzer.analyze(it) }
            // 최근 평균은 여기서 다시 읽는다. state 의 값은 loadRecentAverage 가 따로 채워서, 조언이 먼저 돌면
            // 표본 0으로 보고 "첫 기록" 안내를 잘못 띄울 수 있다(첫 주 비교 문구가 이 값에 달려 있다).
            // 시작일부터 RECENT_AVERAGE_DAYS 일 = 어제까지 7박(오늘 밤은 빠진다).
            val (recentAverage, recentSessions) = loadPeriodReportData(
                currentState.date.minus(RECENT_AVERAGE_DAYS, DateTimeUnit.DAY), RECENT_AVERAGE_DAYS,
            )
            val findings = SleepAdviceAnalyzer.analyze(
                data = data,
                recentAverage = recentAverage.takeIf { recentSessions.isNotEmpty() },
                recentSampleCount = recentSessions.size,
                monthlyContext = currentState.monthlyPatternContext,
                yesterdayFindings = yesterdayFindings,
                yesterday = currentState.prevDayReportData,
                includeComparisonIntro = true,
            )
            // 문구는 리소스 로딩이 필요해 코루틴에서 만든다.
            val seed = data.wakeTime.date.toEpochDays().toInt()
            // 바로 앞에 기록한 밤과 같은 문구가 이어지지 않게 그 밤의 seed 도 넘긴다.
            val previousSeed = recentSessions.map { it.wakeTime.date }.filter { it < data.wakeTime.date }
                .maxOrNull()?.toEpochDays()?.toInt()
            val adviceText = findings.map { it.localizedFallbackText(seed, previousSeed) }.joinToString(separator = "\n\n")
            // 3박 이상 쌓였으면 최근 평균과 점수·깬 횟수를 한 문장으로 비교해 맨 앞에 둔다.
            val recentSummary = RecentNightsSummary.from(data.sleepScore, data.wakeCount, recentSessions)
                ?.let { recentSummaryText(it) }
            val text = listOfNotNull(recentSummary, adviceText.takeIf { it.isNotBlank() }).joinToString(separator = "\n\n")
            _state.update { it.copy(sleepAdvice = ReportContract.SleepAdviceUiState.Ready(text)) }
        }
    }

    /** "최근 3일 평균보다 점수는 6점 높았고, 깬 횟수는 2번 적었어요." */
    private suspend fun recentSummaryText(summary: RecentNightsSummary): String {
        val score = when {
            summary.scoreDelta > 0 -> getString(Res.string.advice_recent_score_up, summary.scoreDelta)
            summary.scoreDelta < 0 -> getString(Res.string.advice_recent_score_down, -summary.scoreDelta)
            else -> getString(Res.string.advice_recent_score_same)
        }
        val wake = when {
            summary.wakeDelta < 0 -> getString(Res.string.advice_recent_wake_fewer, -summary.wakeDelta)
            summary.wakeDelta > 0 -> getString(Res.string.advice_recent_wake_more, summary.wakeDelta)
            else -> getString(Res.string.advice_recent_wake_same)
        }
        return getString(Res.string.advice_recent_summary, summary.nights, score, wake)
    }

    /**
     * 주어진 기간(startDate부터 totalDays일)의 모든 세션을 합산/평균해 하나의 [ReportContract.ReportData]로
     * 만든다. 주간 카드, 저번 주 비교, 최근 N일 평균이 모두 이 함수를 공유한다.
     * 해당 기간에 세션이 전혀 없으면 기본값(0)으로 채운 빈 데이터를 반환한다.
     */
    private suspend fun loadPeriodReportData(
        startDate: LocalDate,
        totalDays: Int
    ): Pair<ReportContract.ReportData, List<SleepSession>> {
        // 조회 범위는 양 끝을 포함하므로 마지막 날은 startDate + (totalDays - 1)이다(예전엔 하루가 더 들어가
        // 주간 집계에 다음 주 월요일이 섞였다).
        val endDate = startDate.plus(totalDays - 1, DateTimeUnit.DAY)
        // 하루에 세션이 여럿이면 가장 긴 세션만 쓴다. 평균은 세션이 있었던 날 수로 나눈다.
        val sessions = sleepSessionRepository.getSessionByDateRange(startDate, endDate).longestPerDay()
        val targetDays = (0 until totalDays).map { startDate.plus(it, DateTimeUnit.DAY) }

        if (sessions.isEmpty()) {
            return Pair(
                ReportContract.ReportData(
                    sessionId = "",
                    bedTime = startDate.atTime(DEFAULT_BED_HOUR, DEFAULT_BED_MINUTE),
                    wakeTime = startDate.plus(1, DateTimeUnit.DAY)
                        .atTime(DEFAULT_WAKE_HOUR, DEFAULT_WAKE_MINUTE),
                    sleepScore = 0,
                    sleepLatencyMinutes = 0.0,

                    environmentHistory = emptyList(),
                    awakeMinutes = 0.0,
                    lightMinutes = 0.0,
                    deepMinutes = 0.0,
                    remMinutes = 0.0,
                    sleepMinutes = 0.0,
                    targetMinutes = 0.0,
                    stageTimeline = emptyList(),
                    wakeCount = 0,

                    avgNoise = 0f,
                    isNoiseDanger = false,

                    dailyBedTimes = emptyMap(),
                    dailyWakeTimes = emptyMap(),
                    dailySleepMinutes = emptyMap(),
                    dailyScores = emptyMap(),
                    dailySleepLatencyMinutes = emptyMap(),
                    dailyWakeCounts = emptyMap(),

                    totalWakeCount = 0,
                    dailyAvgNoises = emptyMap(),
                ),
                sessions
            )
        }
        Napier.d("sessions=$sessions")
        val sessionReports = sessions.map { it to it.toReportData() }
        Napier.d("sessionReports=$sessionReports")

        val dailyBedTimesMap = sessionReports.associate { (session, report) ->
            session.date to report.bedTime
        }
        val dailyWakeTimesMap = sessionReports.associate { (session, report) ->
            session.date to report.wakeTime
        }

        val avgBedTime = sessionReports
            .map { it.second.bedTime }
            .let { times ->
                val avgMinutesFromBase = times.map { time ->
                    val totalMinutes = time.hour * 60 + time.minute
                    if (totalMinutes < 1080) totalMinutes + 1440 else totalMinutes
                }.average().toInt()

                val finalMinutes = (avgMinutesFromBase % 1440)
                val hour = finalMinutes / 60
                val minute = finalMinutes % 60

                LocalDateTime(startDate.year, startDate.month, startDate.day, hour, minute)
            }
        val avgWakeTime = sessionReports
            .map { it.second.wakeTime }
            .let { times ->
                val avgMinutesFromBase = times.map { time ->
                    val totalMinutes = time.hour * 60 + time.minute
                    if (totalMinutes < 720) totalMinutes + 1440 else totalMinutes
                }.average().toInt()

                val finalMinutes = (avgMinutesFromBase % 1440)
                val hour = finalMinutes / 60
                val minute = finalMinutes % 60

                LocalDateTime(startDate.year, startDate.month, startDate.day, hour, minute)
            }

        val userContext = authRepository.getUserContext()

        return Pair(
            ReportContract.ReportData(
                sessionId = generateSessionId(user = userContext),
                bedTime = avgBedTime,
                wakeTime = avgWakeTime,
                sleepScore = sessions.map { it.sleepScore }.average().roundToInt(),
                sleepLatencyMinutes = sessions.map { it.duration.sleepLatencyMinutes }.average(),

                environmentHistory = sessions.flatMap { it.environment.history },
                awakeMinutes = sessions.sumOf { it.duration.awakeMinutes },
                lightMinutes = sessions.sumOf { it.duration.lightMinutes },
                deepMinutes = sessions.sumOf { it.duration.deepMinutes },
                remMinutes = sessions.sumOf { it.duration.remMinutes },
                sleepMinutes = sessions.sumOf { it.duration.lightMinutes + it.duration.deepMinutes + it.duration.remMinutes },
                targetMinutes = sessions.sumOf { it.duration.targetMinutes },
                stageTimeline = sessions.flatMap { it.stageTimeline },

                wakeCount = sessions.sumOf { it.wakeCount },

                avgNoise = NoiseLevel.leq(
                    sessions.flatMap { session -> session.environment.history.map { it.noise }.filter { it > 0f } }
                ) ?: sessions.map { it.environment.stats.noise.avg }.filter { it > 0f }.average().toFloat().takeIf { it.isFinite() } ?: 0f,
                isNoiseDanger = sessions.any { it.environment.flags.isNoiseDanger },

                dailyBedTimes = dailyBedTimesMap,
                dailyWakeTimes = dailyWakeTimesMap,
                dailySleepMinutes = targetDays.mapNotNull { date ->
                    sessions.find { it.date == date }?.let { date to it.asleepMinutes }
                }.toMap(),
                dailyScores = targetDays.mapNotNull { date ->
                    sessions.find { it.date == date }?.let { date to it.sleepScore }
                }.toMap(),
                dailySleepLatencyMinutes = targetDays.mapNotNull { date ->
                    sessions.find { it.date == date }?.let { date to it.duration.sleepLatencyMinutes }
                }.toMap(),
                dailyWakeCounts = targetDays.mapNotNull { date ->
                    sessions.find { it.date == date }?.let { date to it.wakeCount }
                }.toMap(),
                dailyAvgNoises = targetDays.mapNotNull { date ->
                    sessions.find { it.date == date }?.let { session ->
                        date to (NoiseLevel.leq(session.environment.history.map { it.noise }.filter { it > 0f })
                            ?: session.environment.stats.noise.avg)
                    }
                }.toMap(),
                dailyDeepMinutes = targetDays.mapNotNull { date ->
                    sessions.find { it.date == date }?.let { date to it.duration.deepMinutes }
                }.toMap(),
                totalWakeCount = sessions.sumOf { it.wakeCount }
            ),
            sessions
        )
    }

    private companion object {
        // 기록이 없을 때 쓰는 자리표시자 시각.
        // 예전에는 이 값들을 AlarmViewModel 과 마찬가지로 '쓰기가 한 번도 없는'
        // _trackingState 의 기본값에서 읽어 왔다. 실제 측정값처럼 보이지만 언제나
        // 23:00~07:00 고정이었다. 고정값이라는 사실이 드러나도록 상수로 옮겼다.
        const val DEFAULT_BED_HOUR = 23
        const val DEFAULT_BED_MINUTE = 0
        const val DEFAULT_WAKE_HOUR = 7
        const val DEFAULT_WAKE_MINUTE = 0

        /** 최근 평균 계산 구간(일). 7일이면 주중/주말이 한 번씩 들어가 치우침이 덜하다. */
        const val RECENT_AVERAGE_DAYS = 7

        /** 요일 패턴(평일/주말, 특정 요일) 판정 구간(일). 요일마다 4회 이상 들어가야 표본이 된다. */
        const val MONTHLY_PATTERN_DAYS = 28

        /**
         * 측정 종료 직후의 세션 조회 재시도 예산(20 × 500ms = 10초).
         *
         * 저장은 fire-and-forget 서비스에서 ML 추론 → DB insert → 서버 전송 순으로 일어나므로
         * 리포트 진입 시점에 아직 커밋 전일 수 있다. 예전 1초(5 × 200ms)로는 밤새 분량의
         * 추론을 따라잡지 못해 거의 항상 데모 리포트로 떨어졌다.
         */
        const val SESSION_LOOKUP_RETRIES = 20
        const val SESSION_LOOKUP_RETRY_DELAY_MS = 500L
    }
}

/** AI 조언 맥락에 담는 깬 순간 최대 개수(프롬프트가 길어지지 않게). */
