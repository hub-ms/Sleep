package com.somniwave.app.data.remote.dto.request

import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.domain.model.SleepStage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 완성된 수면 리포트를 서버에 백업할 때 보내는 본문(`POST /sleep/session`).
 * 서버는 이 JSON을 그대로 저장하고, 위젯 브리핑을 만들 때 일부 필드를 읽는다.
 */
@Serializable
data class SleepSessionRequest(
    @SerialName("sessionId") val sessionId: String,
    @SerialName("date") val date: LocalDate,

    @SerialName("awakeMinutes") val awakeMinutes: Double,
    @SerialName("lightSleepMinutes") val lightSleepMinutes: Double,
    @SerialName("deepSleepMinutes") val deepSleepMinutes: Double,
    @SerialName("remSleepMinutes") val remSleepMinutes: Double,
    @SerialName("sleepLatencyMinutes") val sleepLatencyMinutes: Double,

    @SerialName("sleepEfficiency") val sleepEfficiency: Int,
    @SerialName("wakeCount") val wakeCount: Int,

    @SerialName("createdAt") val createdAt: Long,

    /**
     * 서버가 같은 세션의 중복 업로드 중 어느 쪽이 최신인지 판단하는 값(epoch millis).
     * 리포트는 측정 종료 시 한 번 만들어지고 이후 바뀌지 않으므로 [createdAt]과 같은 값을 보낸다.
     */
    @SerialName("updatedAt") val updatedAt: Long,

    /** 밤사이 평균 소음(dB). 위젯 브리핑의 수면 환경 요약에 쓴다. */
    @SerialName("avgNoiseDb") val avgNoiseDb: Float? = null,

    @SerialName("stages")
    val stages: List<SleepStage>,

    // ── 기록 복원용(12-10 추가). 예전 앱이 올린 백업에는 없으므로 모두 기본값을 둔다. ──
    @SerialName("wakeTime") val wakeTime: LocalDateTime? = null,
    @SerialName("targetMinutes") val targetMinutes: Double? = null,
    @SerialName("playedMusicName") val playedMusicName: String? = null,
    @SerialName("noiseHistory") val noiseHistory: List<EnvironmentFeature.Snapshot>? = null,
    @SerialName("noiseStats") val noiseStats: EnvironmentFeature.Statistics? = null,
    @SerialName("noiseFlags") val noiseFlags: EnvironmentFeature.Flag? = null,
)

/** `GET /sleep/sessions` 한 페이지. 항목은 앱이 올렸던 [SleepSessionRequest] 본문 그대로다. */
@Serializable
data class SleepSessionPage(
    @SerialName("sessions") val sessions: List<SleepSessionRequest> = emptyList(),
    @SerialName("hasNext") val hasNext: Boolean = false,
)
