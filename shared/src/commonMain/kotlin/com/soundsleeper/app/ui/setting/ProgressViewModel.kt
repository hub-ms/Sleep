package com.soundsleeper.app.ui.setting

import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.domain.model.Progress
import com.soundsleeper.app.domain.model.ProgressRules
import com.soundsleeper.app.domain.repository.ProgressRepository
import com.soundsleeper.app.domain.repository.SleepSessionRepository
import com.soundsleeper.app.domain.repository.TokenRepository
import com.soundsleeper.app.ui.common.AppScopedScreenModel
import com.soundsleeper.app.util.PreferencesKeys
import io.github.aakira.napier.Napier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import kotlin.time.Clock

data class ProgressState(
    /** 평생 누적 별 개수 — 화면은 ProgressRules.constellationProgressFor(totalStars)로 지금 별자리를 구한다. */
    val totalStars: Int = 0,
    val streakDays: Int = 0,
    // 스트릭 계산에 쓴 것과 같은 날짜 집합 — 계정 화면의 연속 기록 캘린더가 그대로 재사용한다.
    val markedDates: Set<LocalDate> = emptySet(),
)

/**
 * 계정 화면의 밤하늘 별자리(별 적립)/스트릭.
 *
 * 비로그인(게스트)은 전부 로컬 전용(ObservableSettings)이다. 로그인 사용자는 서버가 단일
 * 진실원천이다(기기 변경·재설치에도 유지되도록) — 로컬 값은 오프라인 캐시 + 낙관적 업데이트
 * 버퍼로만 쓴다. AuthViewModel 과는 무관하게 독립된 책임으로 분리했다. 화면에 들어올 때마다
 * [refresh]를 불러 최근 측정 기록을 다시 확인한다.
 *
 * 별은 오직 연속 수면 측정 기록([awardStarsForNewSessions])으로만 쌓인다 — 데일리 미션
 * 체크 같은 다른 적립 경로는 없다.
 */
class ProgressViewModel(
    private val settings: ObservableSettings,
    private val sleepSessionRepository: SleepSessionRepository,
    private val progressRepository: ProgressRepository,
    private val tokenRepository: TokenRepository,
) : AppScopedScreenModel() {

    private val _state = MutableStateFlow(ProgressState())
    val state = _state.asStateFlow()

    init {
        modelScope.launch { refresh() }
    }

    private fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
    private fun zoneId(): String = TimeZone.currentSystemDefault().id

    fun refresh() {
        modelScope.launch {
            if (tokenRepository.isLoggedIn().first() && refreshFromServer()) return@launch
            // 게스트거나, 로그인 상태인데 서버 조회가 실패(오프라인 등)했을 때는 로컬 계산으로 대체한다.

            val recentSessions = runCatching {
                sleepSessionRepository.getRecentSessions(SESSION_LOOKBACK_DAYS)
            }.getOrDefault(emptyList())
            val sessionDates = recentSessions.map { it.date }.toSet()

            awardStarsForNewSessions(sessionDates)
            val streak = calculateStreak(sessionDates)

            _state.update { buildState(streakDays = streak, markedDates = sessionDates) }
        }
    }

    /** 로그인 사용자용 경로. 서버가 돌려준 값으로 화면 상태를 덮어쓴다. */
    private suspend fun refreshFromServer(): Boolean {
        val snapshot = runCatching {
            progressRepository.fetchProgress(today(), zoneId()).getOrThrow()
        }.onFailure {
            Napier.d("진행도 서버 동기화 실패, 로컬 값으로 대체합니다: ${it.message}")
        }.getOrNull() ?: return false

        applyServerSnapshot(snapshot)
        return true
    }

    /** 서버 응답을 로컬 캐시에도 맞춰 둔다 — 다음 오프라인 진입 시 폴백 기준이 최신이 되도록. */
    private fun applyServerSnapshot(snapshot: Progress) {
        settings.putInt(PreferencesKeys.Progress.TOTAL_STARS, snapshot.totalStars)
        _state.update {
            ProgressState(
                totalStars = snapshot.totalStars,
                streakDays = snapshot.streakDays,
                markedDates = snapshot.markedDates,
            )
        }
    }

    private fun buildState(streakDays: Int, markedDates: Set<LocalDate>): ProgressState {
        val totalStars = settings.getInt(PreferencesKeys.Progress.TOTAL_STARS, 0)
        return ProgressState(
            totalStars = totalStars,
            streakDays = streakDays,
            markedDates = markedDates,
        )
    }

    private fun addStars(amount: Int) {
        val current = settings.getInt(PreferencesKeys.Progress.TOTAL_STARS, 0)
        settings.putInt(PreferencesKeys.Progress.TOTAL_STARS, current + amount)
    }

    /** 새로 쌓인 수면 측정일만큼 별을 지급한다. 마지막으로 센 날짜를 저장해 중복 지급을 막는다. */
    private fun awardStarsForNewSessions(sessionDates: Set<LocalDate>) {
        val lastCountedStr = settings.getString(PreferencesKeys.Progress.LAST_COUNTED_SESSION_DATE, "")
        val lastCounted = lastCountedStr.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val newDates = sessionDates.filter { lastCounted == null || it > lastCounted }.sorted()
        if (newDates.isEmpty()) return
        addStars(newDates.size * ProgressRules.STARS_PER_TRACKED_NIGHT)
        settings.putString(PreferencesKeys.Progress.LAST_COUNTED_SESSION_DATE, newDates.last().toString())
    }

    /** 오늘(또는 어제까지)부터 거슬러 연속으로 측정 기록이 있는 날수. */
    private fun calculateStreak(sessionDates: Set<LocalDate>): Int {
        var streak = 0
        var cursor = today()
        // 오늘 밤 측정을 아직 안 했을 뿐인데 스트릭이 0으로 끊긴 것처럼 보이지 않도록,
        // 오늘 기록이 없으면 어제부터 센다.
        if (cursor !in sessionDates) cursor = cursor.minus(1, DateTimeUnit.DAY)
        while (cursor in sessionDates) {
            streak++
            cursor = cursor.minus(1, DateTimeUnit.DAY)
        }
        return streak
    }

    companion object {
        private const val SESSION_LOOKBACK_DAYS = 120
    }
}
