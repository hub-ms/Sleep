

package com.somniwave.app.data.local.repository

import com.somniwave.app.util.NoiseLevel
import com.somniwave.app.data.local.PendingSessionSyncStore
import com.somniwave.app.data.local.dao.SleepSessionDao
import com.somniwave.app.data.remote.api.SleepSessionApi
import com.somniwave.app.data.remote.mapper.toDomain
import com.somniwave.app.data.remote.mapper.toRequest
import com.somniwave.app.data.sleep.PredictionHistoryManager
import com.somniwave.app.data.sleep.SleepSessionFactory
import com.somniwave.app.data.sleep.SleepStageTimelineGenerator
import com.somniwave.app.data.sleep.SleepStatisticsCalculator
import com.somniwave.app.util.DisplayStageRules
import com.somniwave.app.util.SleepAnalyzer
import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.domain.model.SleepAnalysis
import com.somniwave.app.domain.model.SignalSample
import com.somniwave.app.domain.model.SleepSession
import com.somniwave.app.domain.model.SmartWakeResult
import com.somniwave.app.domain.repository.SleepSessionRepository
import com.somniwave.app.domain.model.Stats
import io.github.aakira.napier.Napier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.concurrent.Volatile
import kotlin.time.Instant
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

/**
 * 수면 측정/분석/저장의 실제 구현체. [AndroidTrackingManager]가 매 30초 윈도우마다
 * [analyzeSleepData]를 호출하고, 측정이 끝나면 [analyzeSleepSession]을 호출해 최종 리포트를 만들고 저장한다.
 */
class SleepSessionRepositoryImpl(
    private val sleepSessionDao: SleepSessionDao,
    private val sleepSessionApi: SleepSessionApi,
    private val predictionHistoryManager: PredictionHistoryManager,
    private val sleepStatisticsCalculator: SleepStatisticsCalculator,
    private val sleepStageTimelineGenerator: SleepStageTimelineGenerator,
    private val sleepSessionFactory: SleepSessionFactory,
    private val sleepAnalyzer: SleepAnalyzer,
    /** 업로드 실패한 세션 ID 목록. null 이면 재시도 없이 예전처럼 동작한다(테스트용). */
    private val pendingSync: PendingSessionSyncStore? = null,
) : SleepSessionRepository {

    private var latestEnvironmentContext: EnvironmentFeature? = null

    @Volatile
    private var isSessionAnalyzing = false

    /**
     * 측정 종료 시 호출되는 최종 분석 함수. 그동안 쌓인 모든 실시간 예측([predictionHistoryManager])을
     * 모아 수면 단계 타임라인([sleepStageTimelineGenerator])과 단계별 분포([sleepStatisticsCalculator])를
     * 계산하고, 하나의 [SleepSession] 리포트로 조립([sleepSessionFactory])해 DB에 저장한다.
     * 성공/실패와 무관하게 끝나면 예측 히스토리와 분석기 컨텍스트를 반드시 초기화한다.
     */
    override suspend fun analyzeSleepSession(
        timestamps: List<Long>,
        environmentFeatures: List<EnvironmentFeature>,
        sessionId: String,
        playedMusicName: String?,
        signalTimeline: List<SignalSample>,
        smartWake: SmartWakeResult?,
    ): Result<SleepSession> = withContext(Dispatchers.Default) {

        runCatching {
            isSessionAnalyzing = true
            val rawAnalysisList = predictionHistoryManager.getAll()
            Napier.d("analyze: predictions=${rawAnalysisList.size}, timestamps=${timestamps.size}, " + "manager=${Clock.System.hashCode()}")
            if (rawAnalysisList.isEmpty()) {
                QaLog.log(QaEvent.ANALYZE, "sessionId" to sessionId, "result" to "fail", "reason" to "no_predictions", "timestamps" to timestamps.size)
                throw Exception("No analysis data found")
            }

            // 측정 중에는 "지금까지의 정보"만으로 디코딩하므로 각 epoch 가 결정될 당시에는
            // 뒤따르는 맥락이 없었다. 세션이 끝난 지금은 밤 전체가 보이므로 Viterbi 를 한 번
            // 더 돌려 마지막 구간까지 교정하고, 최소 지속시간/REM 잠복기 규칙도 전체 기준으로
            // 다시 적용한다. 길이가 어긋나면(이론상 없지만) 실시간 결과를 그대로 쓴다.
            // 최종 수면도는 밤 전체 피처로 sleep_model.tflite(밤 단위 피처 GBDT)를 다시 돌려 낸다.
            val analysisList = finalizeStages(rawAnalysisList)

            val trackingStartTime = timestamps.firstOrNull() ?: analysisList.first().timestamp
            val sessionDate = Instant.fromEpochMilliseconds(trackingStartTime)
                .toLocalDateTime(TimeZone.currentSystemDefault())
                .date
            val stageTimeline = sleepStageTimelineGenerator.generate(analysisList, sessionId)

            // 🐛 버그 수정(리포트가 전부 0으로 보이던 문제): 예전에는 여기서 모든 필드가 0인
            // 임시 Duration을 만들어 calculateStagesDistribution에 넘겼습니다. 그 함수는
            // `total <= 0`이면 빈 맵을 반환하므로 단계 분포가 **항상** 비어 있었고, 아래
            // sleepSessionFactory도 duration/efficiency/wakeCount를 0으로 하드코딩하고 있어서
            // 측정이 정상적으로 끝나도 리포트의 모든 수치가 0으로 보였습니다. 구간별 실제
            // 길이는 stageTimeline에 이미 들어 있으므로 거기서 계산해 그대로 흘려보냅니다.
            val duration = sleepStatisticsCalculator.calculateDuration(stageTimeline)
            val stagesDistribution = sleepStatisticsCalculator.calculateStagesDistribution(duration)
            val sleepEfficiency = sleepStatisticsCalculator.calculateSleepEfficiency(duration)
            val wakeCount = sleepStatisticsCalculator.countWakeEpisodes(stageTimeline)

            // 평균 소음은 소음계 LAeq 와 같은 에너지 평균으로 낸다(dB 산술평균은 소음계와 어긋난다).
            val bucketNoises = environmentFeatures.map { it.snapshot.noise }
            val sessionNoiseStats = Stats.from(bucketNoises).let { stats ->
                NoiseLevel.leq(bucketNoises)?.let { stats.copy(avg = it) } ?: stats
            }
            val sessionNoiseDanger = environmentFeatures.any { it.flag.isNoiseDanger }
            val now = Clock.System.now().toEpochMilliseconds()
            val session = sleepSessionFactory.create(
                sessionId = sessionId,
                sessionDate = sessionDate,
                analysisList = analysisList,
                stageTimeline = stageTimeline,
                stagesDistribution = stagesDistribution,
                duration = duration,
                sleepEfficiency = sleepEfficiency,
                wakeCount = wakeCount,
                environmentFeatures = environmentFeatures,
                sessionNoiseStats = sessionNoiseStats,
                sessionNoiseDanger = sessionNoiseDanger,
                now = now,
                playedMusicName = playedMusicName,
                signalTimeline = signalTimeline,
                smartWake = smartWake,
            )
            QaLog.log(
                QaEvent.ANALYZE, "sessionId" to sessionId, "result" to "ok", "epochs" to analysisList.size,
                "startAt" to trackingStartTime, "date" to sessionDate, "wakeTime" to session.wakeTime,
                "sleepMin" to (duration.lightMinutes + duration.deepMinutes + duration.remMinutes).toInt(),
                "awakeMin" to duration.awakeMinutes.toInt(), "deepMin" to duration.deepMinutes.toInt(),
                "remMin" to duration.remMinutes.toInt(), "latencyMin" to duration.sleepLatencyMinutes.toInt(),
                "efficiency" to sleepEfficiency, "wakeCount" to wakeCount,
            )
            sleepSessionDao.insertSession(session)
            Napier.d("insert sessionId=${session.sessionId}")
            // 새 세션을 올리는 김에 예전에 실패했던 세션도 다시 올려 본다.
            syncPendingSessions()
            QaLog.log(QaEvent.SESSION_SAVE, "sessionId" to session.sessionId, "step" to "local_insert", "result" to "ok", "mode" to "insert_or_replace")
            syncSession(session)
            session
        }.also {
            predictionHistoryManager.clear()
            sleepAnalyzer.resetContext()
            isSessionAnalyzing = false
        }
    }
    /**
     * 세션을 서버에 백업 동기화한다. 실패해도 로컬 저장은 이미 끝났으므로 화면을 막지 않고,
     * 세션 ID 를 [pendingSync] 에 넣어 다음 로그인·다음 측정 저장 때 다시 올린다.
     * 서버는 (userId, sessionId) upsert 라 같은 세션을 여러 번 올려도 중복되지 않는다.
     */
    private suspend fun syncSession(
        session: SleepSession
    ): Boolean {
        return runCatching {
            sleepSessionApi.saveSession(
                session.toRequest()
            ).getOrThrow()
        }.onSuccess {
            pendingSync?.remove(session.sessionId)
            QaLog.log(QaEvent.SESSION_SAVE, "sessionId" to session.sessionId, "step" to "server_sync", "result" to "ok")
        }.onFailure {
            pendingSync?.add(session.sessionId)
            QaLog.log(
                QaEvent.SESSION_SAVE, "sessionId" to session.sessionId, "step" to "server_sync", "result" to "fail",
                "error" to it::class.simpleName, "retryQueued" to (pendingSync != null),
            )
            Napier.e(
                "수면 세션 서버 동기화 실패",
                it
            )
        }.isSuccess
    }

    override suspend fun syncPendingSessions(): Int {
        val store = pendingSync ?: return 0
        var synced = 0
        for (id in store.pendingIds()) {
            // 그사이 지워진 세션은 올릴 게 없으니 목록에서만 뺀다.
            val session = sleepSessionDao.getSessionById(id)
            if (session == null) {
                store.remove(id)
                continue
            }
            if (syncSession(session)) synced++ else break // 네트워크가 안 되면 나머지도 실패하니 멈춘다.
        }
        return synced
    }

    /** 특정 날짜의 세션을 가져온다(리포트 화면에서 날짜 선택 시 사용). */
    override suspend fun getSessionByDate(date: LocalDate): SleepSession? =
        sleepSessionDao.getSessionByDate(date)

    /** 날짜 범위 내의 세션들을 가져온다(주간 리포트/캘린더 등에서 사용). */
    override suspend fun getSessionByDateRange(
        fromEpochMs: LocalDate,
        toEpochMs: LocalDate
    ): List<SleepSession> =
        sleepSessionDao.getSessionsByDateRange(fromEpochMs, toEpochMs)

    /**
     * 세션을 로컬에서 지운 뒤 서버 백업도 지운다(리포트 화면의 삭제 기능, 또는 측정 취소 시).
     * 로컬 삭제가 우선이다 — 오프라인이거나 서버 호출이 실패해도 화면에서는 바로 사라지고,
     * 실패는 로그로만 남긴다(서버는 같은 요청을 멱등하게 처리하므로 재시도해도 안전).
     */
    override suspend fun deleteSession(sessionId: String) {
        sleepSessionDao.deleteSession(sessionId)
        sleepSessionApi.deleteSession(sessionId).onFailure {
            Napier.w("서버 세션 삭제 실패(sessionId=$sessionId): ${it.message}")
        }
    }

    /** 측정 시작 전 모델이 준비됐는지 확인한다. 준비 안 됐으면 측정을 시작하지 않도록 실패를 반환한다. */
    override suspend fun initializeModel(): Result<Unit> {
        return if (sleepAnalyzer.isReady()) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("모델 초기화 실패"))
        }
    }

    /**
     * 세션 종료 시, 밤 전체를 다시 Viterbi 디코딩한 결과로 각 예측의 수면단계를 갈아끼운다.
     * 타임스탬프/지속시간/환경 정보 등 나머지 필드는 그대로 둔다.
     *
     * 길이가 맞지 않으면(모델 미초기화로 확률 이력이 비었거나, mock 경로 등) 실시간 결과를
     * 그대로 쓴다 — 억지로 맞추다 타임라인이 밀리는 것보다 낫다.
     */
    private fun finalizeStages(analysisList: List<SleepAnalysis>): List<SleepAnalysis> {
        // 디코더 결과에 표시 규칙(입면 직후 REM 억제)을 얹어 저장한다 — 리포트·측정 중 화면이 같은 기준을 쓴다.
        val finalStages = DisplayStageRules.applyToNight(sleepAnalyzer.finalizeHypnogram())
        if (finalStages.size != analysisList.size) {
            Napier.d(
                "최종 디코딩 건너뜀: 확률 이력 ${finalStages.size} != 예측 ${analysisList.size}"
            )
            return analysisList
        }
        var changed = 0
        val result = analysisList.mapIndexed { index, analysis ->
            val stage = finalStages[index]
            if (stage == analysis.predictionStageType) {
                analysis
            } else {
                changed++
                analysis.copy(predictionStageType = stage)
            }
        }
        Napier.d("최종 Viterbi 디코딩: ${analysisList.size}개 중 ${changed}개 단계 교정")
        return result
    }

    /**
     * [AndroidTrackingManager.handleWindow]가 30초마다 호출하는 실시간 분석 입구.
     * 실제 추론은 [sleepAnalyzer.analyzeWindow]에 위임하고, 성공한 예측을
     * [predictionHistoryManager]에 쌓아 두어 측정 종료 시 [analyzeSleepSession]이 쓸 수 있게 한다.
     */
    override suspend fun analyzeSleepData(
        sensorData: List<FloatArray>,
        environmentFeature: EnvironmentFeature?,
    ): Result<SleepAnalysis> = withContext(Dispatchers.Default) {
        val environmentFeature = environmentFeature ?: latestEnvironmentContext

        // 🐛 버그 수정(time_feature 채널이 항상 0이던 문제): 예전에는 세션 시작 시각을
        // `predictionHistory`라는 이 클래스의 로컬 리스트에서 읽었는데, 그 리스트에는 **아무도
        // 값을 넣지 않습니다**(예측은 전부 predictionHistoryManager로 들어갑니다). 그래서
        // firstOrNull()이 항상 null이 되어 sessionStartTime이 매 윈도우마다 "지금"으로
        // 계산됐고, 결과적으로 경과시간이 늘 0 → SleepAnalyzer의
        // `timeFeature = min(경과 / 8시간, 1.0)`이 **모든 epoch에서 0.0**이었습니다.
        // 학습 쪽 time_feature는 0~1로 변하는 값이라(ml/script/preprocess.py), 7채널 중 하나가
        // 학습/서빙에서 완전히 다른 분포로 들어가는 상태였습니다 — AccelChannels의 심박 채널
        // 제거와 같은 종류의 학습/서빙 불일치입니다. 실제 저장소인 predictionHistoryManager에서
        // 첫 예측의 타임스탬프(=세션 시작)를 읽습니다. 첫 윈도우에서는 비어 있으므로 "지금"이
        // 그대로 세션 시작이 되어 경과 0이 맞습니다.
        val history = predictionHistoryManager.getAll()
        val sessionStartTime = history.firstOrNull()?.timestamp ?: Clock.System.now().toEpochMilliseconds()

        // 심박 수집 경로는 없다 — 모델의 심박 6열은 항상 0(hr_available = 0)이다.

        sleepAnalyzer.analyzeWindow(sensorData, environmentFeature, sessionStartTime)
        .onSuccess { analysis ->
            Napier.d("analyzeWindow success, isSessionAnalyzing=$isSessionAnalyzing")
            if (!isSessionAnalyzing) {
                predictionHistoryManager.add(analysis)
                Napier.d("predictionHistory size=${history.size + 1}")
            }
        }
        .onFailure { Napier.e("analyzeWindow 실패", it) }
    }

    /** 분류기 리소스를 해제한다(앱 종료 등). */
    override fun closeModel() {
        sleepAnalyzer.close()
    }

    /** 모델이 추론 가능한 상태인지 반환한다. */
    override fun isReady(): Boolean = sleepAnalyzer.isReady()

    /** AndroidTrackingManager가 매 버킷 계산한 환경(소음) 정보를 최신값으로 갱신해 둔다. */
    override suspend fun updateEnvironmentContext(feature: EnvironmentFeature): Result<Unit> {
        latestEnvironmentContext = feature
        return Result.success(Unit)
    }

    /** 해당 연/월에 실제로 세션이 존재하는 날짜 목록을 가져온다(리포트 캘린더 표시용). */
    override suspend fun getSessionDatesByMonth(
        year: String,
        month: String
    ): List<LocalDate> = sleepSessionDao.getSessionDatesByMonth(year, month)

    /** 가장 최근에 저장된 세션을 가져온다(세션ID 없이 리포트 화면에 처음 들어왔을 때 사용). */
    override suspend fun getLatestSession(): SleepSession? = withContext(Dispatchers.IO) { sleepSessionDao.getLatestSession() }

    /** 특정 세션 ID로 세션을 가져온다(측정을 막 끝내고 리포트로 넘어왔을 때 그 세션을 바로 열기 위함). */
    override suspend fun getSessionById(sessionId: String): SleepSession? =
        withContext(Dispatchers.IO) { sleepSessionDao.getSessionById(sessionId) }

    /**
     * "데이터 초기화". 서버 삭제가 실패하면 로컬은 그대로 둔다 — 로컬만 비우면 서버엔
     * 기록이 남아 있다가 다음 동기화에서 되살아나 보일 수 있다(withdraw()와 같은 순서).
     */
    override suspend fun deleteAllSessions(): Result<Unit> =
        sleepSessionApi.deleteAllSessions().onSuccess {
            sleepSessionDao.deleteAllSessions()
            pendingSync?.clear()
        }

    override fun pendingSyncCount(): Int = pendingSync?.pendingIds()?.size ?: 0

    override suspend fun restoreFromServer(): Result<Int> = runCatching {
        var page = 0
        var inserted = 0
        while (page < MAX_RESTORE_PAGES) {
            val result = sleepSessionApi.fetchSessions(page).getOrThrow()
            for (remote in result.sessions) {
                if (sleepSessionDao.getSessionById(remote.sessionId) != null) continue
                val session = runCatching { remote.toDomain(sleepStatisticsCalculator) }
                    .onFailure { Napier.w("복원 건너뜀(sessionId=${remote.sessionId}): ${it.message}") }
                    .getOrNull() ?: continue
                sleepSessionDao.insertSession(session)
                inserted++
            }
            if (!result.hasNext) break
            page++
        }
        QaLog.log(QaEvent.SESSION_SAVE, "step" to "server_restore", "result" to "ok", "inserted" to inserted)
        inserted
    }.onFailure { Napier.e("서버 기록 복원 실패", it) }

    override suspend fun deleteAllLocalSessions(): Result<Unit> = runCatching {
        sleepSessionDao.deleteAllSessions()
        pendingSync?.clear()
    }

    private companion object {
        /** 50건 × 40쪽 = 2,000박. 서버 응답이 이상해도 끝없이 돌지 않게 막는다. */
        const val MAX_RESTORE_PAGES = 40
    }
}
