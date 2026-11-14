package com.soundsleeper.app.data.local.repository

import com.soundsleeper.app.data.remote.api.ProgressApi
import com.soundsleeper.app.data.remote.mapper.toDomain
import com.soundsleeper.app.domain.model.Progress
import com.soundsleeper.app.domain.repository.ProgressRepository
import kotlinx.datetime.LocalDate

class ProgressRepositoryImpl(
    private val api: ProgressApi,
) : ProgressRepository {

    override suspend fun fetchProgress(localDate: LocalDate, zoneId: String): Result<Progress> =
        api.getProgress(localDate, zoneId).map { it.toDomain() }
}
