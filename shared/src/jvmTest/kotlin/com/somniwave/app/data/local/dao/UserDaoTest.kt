package com.somniwave.app.data.local.dao

import com.somniwave.app.data.local.UserEntity
import com.somniwave.app.testing.inMemoryDatabase
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UserDaoTest {

    private fun user(id: Long, premium: Boolean = false) = UserEntity(
        userId = id, email = null, nickname = "u$id", isPremium = premium, isActive = true,
        lastLoginAt = null, createdAt = LocalDateTime(2026, 12, 1, 0, 0), updatedAt = null,
    )

    @Test
    fun `다른 계정으로 저장하면 이전 계정 행은 남지 않는다`() {
        val db = inMemoryDatabase()
        val dao = UserDao(db)

        dao.upsertUser(user(1L, premium = true))
        dao.upsertUser(user(2L))

        assertEquals(listOf(2L), db.userEntityQueries.getUser().executeAsList().map { it.userId })
    }

    @Test
    fun `프리미엄 갱신은 지정한 사용자 행에 반영된다`() {
        val dao = UserDao(inMemoryDatabase())
        dao.upsertUser(user(7L))

        dao.updatePremiumStatus(7L, true)

        assertTrue(dao.getUser()!!.isPremium)
    }
}
