package com.soundsleeper.app.domain.model

import com.benasher44.uuid.uuid4
import com.soundsleeper.app.enum_.SleepStageType
import com.soundsleeper.app.util.IdGenerator
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Duration

@Serializable
data class SleepStage(
    val id: String = uuid4().toString(),
    val sessionId: String,
    val type: SleepStageType,
    val startTime: LocalDateTime,
    val duration: Duration
)