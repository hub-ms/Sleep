package com.soundsleeper.app.domain.repository

import com.soundsleeper.app.domain.model.Progress
import kotlinx.datetime.LocalDate

/** 로그인 사용자의 밤하늘 별자리(별 적립)/스트릭 — 서버가 단일 진실원천이다. */
interface ProgressRepository {
    suspend fun fetchProgress(localDate: LocalDate, zoneId: String): Result<Progress>
}
