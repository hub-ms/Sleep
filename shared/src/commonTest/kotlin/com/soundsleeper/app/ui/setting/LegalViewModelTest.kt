package com.soundsleeper.app.ui.setting

import com.soundsleeper.app.domain.model.LegalDocument
import com.soundsleeper.app.domain.repository.LegalRepository
import com.soundsleeper.app.enum_.LegalType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LegalViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `load updates state to Success when repository load succeeds`() = runTest {
        val repo = FakeLegalRepository(isSuccess = true)
        val vm = LegalViewModel(LegalType.TERMS, repo)

        runCurrent()

        assertTrue(vm.state.value is LegalUiState.Success)
        val successState = vm.state.value as LegalUiState.Success
        assertEquals("1.0", successState.document.version)
    }

    @Test
    fun `load updates state to Error when repository load fails`() = runTest {
        val repo = FakeLegalRepository(isSuccess = false)
        val vm = LegalViewModel(LegalType.PRIVACY, repo)

        runCurrent()

        assertTrue(vm.state.value is LegalUiState.Error)
    }

    private class FakeLegalRepository(private val isSuccess: Boolean) : LegalRepository {
        override suspend fun load(type: LegalType): LegalDocument {
            if (isSuccess) {
                return LegalDocument(
                    type = type.name,
                    version = "1.0",
                    effectiveDate = "2026-01-01",
                    updatedDate = "2026-01-01",
                    footerNote = "Note",
                    sections = emptyList(),
                )
            } else {
                throw RuntimeException("Load failed")
            }
        }
    }
}
