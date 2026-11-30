package com.soundsleeper.app.ui.setting

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.soundsleeper.app.domain.model.LegalDocument
import com.soundsleeper.app.domain.repository.LegalRepository
import com.soundsleeper.app.enum_.LegalType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

/** 약관 화면 상태. */
sealed interface LegalUiState {
    /** 불러오는 중. */
    data object Loading : LegalUiState
    /** 문서를 받았다. */
    data class Success(val document: LegalDocument) : LegalUiState
    /** 서버·캐시·번들 모두 실패했다. */
    data object Error : LegalUiState
}

/** 약관(이용약관·개인정보처리방침) 화면 ViewModel. 생성 시 바로 불러온다. */
class LegalViewModel(
    private val type: LegalType,
    private val repository: LegalRepository,
) : ScreenModel {
    private val _state = MutableStateFlow<LegalUiState>(LegalUiState.Loading)
    val state: StateFlow<LegalUiState> = _state.asStateFlow()

    init { load() }

    /** 문서를 (다시) 불러온다. */
    fun load() {
        _state.value = LegalUiState.Loading
        screenModelScope.launch {
            _state.value = try {
                LegalUiState.Success(repository.load(type)).also {
                    QaLog.log(QaEvent.LEGAL_OPEN, "type" to type, "result" to "ok")
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                QaLog.log(QaEvent.LEGAL_OPEN, "type" to type, "result" to "error", "error" to e::class.simpleName)
                LegalUiState.Error
            }
        }
    }
}