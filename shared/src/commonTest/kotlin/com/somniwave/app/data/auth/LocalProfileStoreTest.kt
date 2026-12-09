package com.somniwave.app.data.auth

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LocalProfileStoreTest {

    @Test
    fun `회원번호는 저장 후 유지되고 null 응답은 덮어쓰지 않으며 지우면 사라진다`() {
        val settings = MapSettings()
        val store = LocalProfileStore(settings)

        store.saveMemberNumber("7K2AMQ9X")
        store.saveMemberNumber(null)
        assertEquals("7K2AMQ9X", store.memberNumber.value)
        assertEquals("7K2AMQ9X", LocalProfileStore(settings).memberNumber.value)

        store.clearMemberNumber()
        assertNull(store.memberNumber.value)
    }
}
