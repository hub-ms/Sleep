package com.somniwave.app.domain.repository

import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.domain.model.SleepAnalysis
import com.somniwave.app.domain.model.SignalSample
import com.somniwave.app.domain.model.SleepSession
import com.somniwave.app.domain.model.SmartWakeResult
import kotlinx.datetime.LocalDate

/** 수면 측정의 분석(실시간·종료 시)과 수면 기록 저장·조회·삭제를 담당하는 저장소. */
interface SleepSessionRepository {
    /** 측정 시작 전 수면 단계 모델이 준비됐는지 확인한다. 준비 안 됐으면 실패(측정을 시작하지 않는다). */
    suspend fun initializeModel(): Result<Unit>
    /** 30초 센서 창 하나를 분석해 지금 수면 단계를 추정하고, 종료 시 쓸 수 있게 결과를 쌓아 둔다. */
    suspend fun analyzeSleepData(
        sensorData: List<FloatArray>,
        environmentFeature: EnvironmentFeature?,
    ): Result<SleepAnalysis>
    /** 측정 종료 시 쌓인 예측 전체로 리포트를 만들어 로컬에 저장하고 서버에 백업한다. */
    suspend fun analyzeSleepSession(
        timestamps: List<Long>,
        environmentFeatures: List<EnvironmentFeature> = emptyList(),
        sessionId: String,
        playedMusicName: String? = null,
        signalTimeline: List<SignalSample> = emptyList(),
        smartWake: SmartWakeResult? = null,
    ): Result<SleepSession>
    /** 모델(인터프리터) 자원을 해제한다. */
    fun closeModel()
    /** 모델이 추론할 수 있는 상태인지. */
    fun isReady(): Boolean
    /** 측정 시작일이 [date]인 기록. */
    suspend fun getSessionByDate(date: LocalDate): SleepSession?
    /** 측정 시작일이 범위(양 끝 포함) 안인 기록들. 매개변수 이름과 달리 값은 날짜다. */
    suspend fun getSessionByDateRange(
        fromEpochMs: LocalDate,
        toEpochMs: LocalDate
    ): List<SleepSession>
    /** 그 달에 기록이 있는 날짜들(달력 표시용). [year]는 "2026", [month]는 "11" 같은 문자열이다. */
    suspend fun getSessionDatesByMonth(
        year: String,
        month: String
    ): List<LocalDate>
    /** 가장 최근에 저장된 기록. */
    suspend fun getLatestSession(): SleepSession?
    /** 세션 ID로 기록을 찾는다. */
    suspend fun getSessionById(sessionId: String): SleepSession?
    /** 기록 하나를 로컬에서 지우고 서버 백업 삭제도 요청한다(서버 실패는 무시). */
    suspend fun deleteSession(sessionId: String)
    /** 최신 환경(소음) 정보를 기억해 두었다가 다음 실시간 분석에 함께 쓴다. */
    suspend fun updateEnvironmentContext(feature: EnvironmentFeature): Result<Unit>
    /** "데이터 초기화" — 서버에서 먼저 지우고, 성공했을 때만 로컬도 비운다. */
    suspend fun deleteAllSessions(): Result<Unit>

    /** 게스트 "데이터 초기화" — 서버 백업이 없으므로 기기에 저장된 기록만 지운다. */
    suspend fun deleteAllLocalSessions(): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** 서버 백업에 실패했던 세션을 다시 올린다. 성공한 개수를 돌려준다. */
    suspend fun syncPendingSessions(): Int = 0

    /** 아직 서버에 못 올린 세션 수. */
    fun pendingSyncCount(): Int = 0

    /**
     * 서버 백업을 로컬에 채운다(재로그인·로그인 수단 전환 직후). 로컬에 이미 있는 세션은 건드리지 않는다
     * (로컬 쪽이 깬 원인 등 더 많은 정보를 갖고 있다). 새로 넣은 개수를 돌려준다.
     */
    suspend fun restoreFromServer(): Result<Int> = Result.success(0)
}
