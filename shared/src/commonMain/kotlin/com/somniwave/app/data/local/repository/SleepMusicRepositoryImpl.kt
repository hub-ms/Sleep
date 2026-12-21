package com.somniwave.app.data.local.repository

import com.somniwave.app.data.local.dao.SleepMusicDao
import com.somniwave.app.data.local.mapper.toSleepMusicDomain
import com.somniwave.app.data.local.mapper.toSleepMusicDomainList
import com.somniwave.app.domain.repository.SleepMusicRepository
import com.somniwave.app.domain.model.SeedMusic
import com.somniwave.app.enum_.MusicCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [SleepMusicRepository] 구현(로컬 DB). */
class SleepMusicRepositoryImpl(
    private val sleepMusicDao: SleepMusicDao,
) : SleepMusicRepository {

    override fun getAllMusic(): Flow<List<SeedMusic>> =
        sleepMusicDao.getAllMusicFlow().map { it.toSleepMusicDomainList() }

    override suspend fun getMusicByMusicName(musicName: String): SeedMusic? =
        sleepMusicDao.getMusicByName(musicName)?.toSleepMusicDomain()

    override fun getMusicByCategory(category: MusicCategory): Flow<List<SeedMusic>> =
        sleepMusicDao.getMusicByCategoryFlow(category).map { it.toSleepMusicDomainList() }

    override fun getFavoriteMusic(): Flow<List<SeedMusic>> =
        sleepMusicDao.getFavoriteMusicFlow().map { it.toSleepMusicDomainList() }

    override suspend fun toggleFavorite(musicName: String) {
        sleepMusicDao.toggleFavorite(musicName)
    }
}
