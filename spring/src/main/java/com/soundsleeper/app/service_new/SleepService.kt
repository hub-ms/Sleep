package com.soundsleeper.app.service_new

import com.soundsleeper.app.repository_new.SleepSessionSyncJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 서버에 백업된 수면 기록의 삭제를 담당하는 서비스.
 *
 * 저장(업로드)은 [SleepSessionSyncService]가 맡고, 이 서비스는 리포트 단건 삭제와
 * "데이터 초기화"(전체 삭제)만 처리한다. 모든 삭제는 요청한 사용자 본인의 기록으로 한정된다.
 */
@Service
class SleepService(
    private val sleepSessionSyncJpaRepository: SleepSessionSyncJpaRepository,
) {

    /**
     * 사용자 본인의 수면 기록 하나를 지운다. 없는 세션이어도 예외 없이 끝난다
     * (클라이언트가 오프라인 중 만든 세션은 서버에 아직 없을 수 있으므로 멱등하게 처리).
     * @return 실제로 삭제됐으면 true
     */
    @Transactional
    fun delete(userId: Long, sessionId: String): Boolean =
        sleepSessionSyncJpaRepository.deleteByUserIdAndSessionId(userId, sessionId) > 0

    /** "데이터 초기화" — 계정은 그대로 두고 이 사용자의 수면 기록만 전부 지운다. */
    @Transactional
    fun deleteAllForUser(userId: Long) {
        sleepSessionSyncJpaRepository.deleteAllByUserId(userId)
    }
}
