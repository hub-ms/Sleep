package com.somniwave.app.data.local.dao

import com.somniwave.app.data.local.UserEntity
import kotlinx.coroutines.flow.Flow
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.somniwave.app.data.local.generated.SleepDatabase
import kotlinx.coroutines.Dispatchers

/** 로그인 사용자 캐시 테이블(한 행만 쓴다) DAO. */
class UserDao(db: SleepDatabase) {
    private val queries = db.userEntityQueries

    /**
     * 캐시를 이 사용자 한 명으로 바꾼다. 다른 계정 행이 남으면 getUser(LIMIT 1)가 엉뚱한 행을
     * 읽어 프리미엄 여부가 어긋날 수 있어 지우고 넣는다.
     */
    fun upsertUser(user: UserEntity) = queries.transaction {
        queries.deleteUser()
        queries.upsertUser(user)
    }
    /** 캐시된 사용자(없으면 null). */
    fun getUser(): UserEntity? = queries
        .getUser()
        .executeAsOneOrNull()
    /** 캐시된 사용자의 변화를 흘려보낸다. */
    fun observeUser(): Flow<UserEntity?> = queries
        .getUser()
        .asFlow()
        .mapToOneOrNull(Dispatchers.IO)
    /** 캐시를 비운다. */
    fun deleteUser() = queries.deleteUser()
    /** 프리미엄 여부만 바꾼다. */
    fun updatePremiumStatus(userId: Long, isPremium: Boolean) = queries.updatePremiumStatus(isPremium, userId)
}
