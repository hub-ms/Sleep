package com.soundsleeper.app.data.remote.dto.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `GET /api/sleep-advice/briefing` 응답 — 홈 화면 위젯에 보여줄 "어젯밤 한 줄 요약".
 * 서버(Spring)와 앱이 같은 클래스를 공유한다.
 */
@Serializable
data class SleepBriefingResponse(
    /** 가장 최근 수면 기록을 요약한 문장. 기록이 없으면 첫 측정을 권하는 문장. */
    @SerialName("briefingText") val briefingText: String,
    /** 밤사이 평균 소음을 바탕으로 한 수면 환경 요약. 소음 정보가 없으면 빈 문자열. */
    @SerialName("environmentNoiseSummary") val environmentNoiseSummary: String = "",
    /** 요약의 바탕이 된 수면 날짜("YYYY-MM-DD"). 기록이 없으면 null. */
    @SerialName("sessionDate") val sessionDate: String? = null,
)
