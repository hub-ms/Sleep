package com.soundsleeper.app.service_new

import com.soundsleeper.app.dto_new.response.ProgressResponse
import com.soundsleeper.app.repository_new.SleepSessionJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.ZoneId

/**
 * 밤하늘 별자리(별 적립)/스트릭 — 로그인 사용자는 서버가 단일 진실원천이다(기기
 * 변경·재설치에도 유지되도록). 클라이언트 전용 버전은 ui/setting/ProgressViewModel.kt, 수치
 * 규칙은 [ProgressRules](같은 값을 shared/ProgressRules.kt 와 동기화해야 함).
 *
 * 별 개수는 저장하지 않고 매 요청마다 sleep_sessions에서 재계산한다(연속 측정 기록이 유일한
 * 적립 경로). 그래야 여러 기기가 동시에 요청해도 충돌이 생기지 않고, 영속화해야 하는 별도
 * 상태가 없다.
 */
@Service
class ProgressService(
    private val sleepSessionJpaRepository: SleepSessionJpaRepository,
) {
    @Transactional
    fun getProgress(userId: Long, localDate: LocalDate, zoneId: ZoneId): ProgressResponse {
        val trackedDates = trackedDates(userId, zoneId)
        val streak = calculateStreak(trackedDates, localDate)
        val totalStars = trackedDates.size * ProgressRules.STARS_PER_TRACKED_NIGHT

        return ProgressResponse(
            totalStars = totalStars,
            streakDays = streak,
            markedDates = trackedDates.sorted().takeLast(MAX_MARKED_DATES).map { it.toString() },
        )
    }

    private fun trackedDates(userId: Long, zoneId: ZoneId): Set<LocalDate> =
        sleepSessionJpaRepository.findAllStartAtByUserId(userId)
            .map { it.atZone(zoneId).toLocalDate() }
            .toSet()

    /** 오늘(또는 어제까지)부터 거슬러 연속으로 측정 기록이 있는 날수. ProgressViewModel.calculateStreak 와 같은 알고리즘. */
    private fun calculateStreak(trackedDates: Set<LocalDate>, referenceDate: LocalDate): Int {
        var streak = 0
        var cursor = referenceDate
        if (cursor !in trackedDates) cursor = cursor.minusDays(1)
        while (cursor in trackedDates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    private companion object {
        const val MAX_MARKED_DATES = 120
    }
}
