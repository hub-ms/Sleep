package com.soundsleeper.app.domain.model

import com.benasher44.uuid.uuid4
import com.soundsleeper.app.enum_.SleepStageType
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Duration

/** 리포트 타임라인의 구간 하나(단계, 시작 시각, 길이). */
@Serializable
data class SleepStage(
    val id: String = uuid4().toString(),
    val sessionId: String,
    val type: SleepStageType,
    val startTime: LocalDateTime,
    val duration: Duration
)