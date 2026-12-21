package com.somniwave.app.data.auth

import com.russhwolf.settings.ObservableSettings
import com.somniwave.app.data.local.dao.UserDao
import com.somniwave.app.data.local.mapper.toUserEntity
import com.somniwave.app.domain.model.SubscriptionStatus
import com.somniwave.app.domain.model.User

/** 로그인한 사용자 정보를 로컬 DB(UserEntity)에 캐시한다. 이 캐시가 바뀌면 로그인 상태 흐름도 다시 흐른다. */
class UserCacheManager(
    private val userDao: UserDao,
    private val settings: ObservableSettings,
) {
    /** 사용자 정보를 덮어써 저장한다. */
    fun saveUser(user: User) {
        userDao.upsertUser(user.toUserEntity())

        settings.putLong("logged_in_user_id", user.userId)
        settings.putString("key_user_email", user.email.orEmpty())
    }
    /** 서버가 확인한 구독 상태로 지금 로그인한 사용자 캐시의 프리미엄 여부만 바꾼다. */
    fun updatePremiumStatus(subscriptionStatus: SubscriptionStatus) {
        val userId = userDao.getUser()?.userId ?: return
        userDao.updatePremiumStatus(userId, subscriptionStatus.isPremium)
    }
    /** 캐시된 사용자 정보를 지운다. */
    fun clearUser() {
        userDao.deleteUser()

        settings.remove("logged_in_user_id")
        settings.remove("key_user_email")
        settings.remove("key_user_nickname")
    }
}