package com.soundsleeper.app.domain.model

/** 분 단위로 묶은 소음·움직임 집계. */
data class SleepMinuteAggregate(
    val timestampBucket: Long,
    val avgNoiseDb: Float,
    val maxNoiseDb: Float,
    val minNoiseDb: Float,
    val movementCount: Int
)
