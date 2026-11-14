package com.soundsleeper.app.domain.premium

import com.soundsleeper.app.domain.model.AuthStatus
import com.soundsleeper.app.domain.model.SleepMusic
import com.soundsleeper.app.domain.repository.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PremiumGate(
    authRepository: AuthRepository,
    scope: CoroutineScope,
) {
    private val _isPremium = MutableStateFlow(false)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    private val _isResolved = MutableStateFlow(false)
    val isResolved: StateFlow<Boolean> = _isResolved.asStateFlow()

    val canAutoApplyRecommendation: Boolean
        get() = isPremium.value

    val canCustomizeTimer: Boolean
        get() = isPremium.value

    init {
        scope.launch {
            authRepository.observeAuthStatus()
                .catch { emit(AuthStatus.NotLoggedIn) }
                .collect { status ->
                    _isPremium.value = (status as? AuthStatus.LoggedIn)?.user?.isPremium == true
                    _isResolved.value = true
                }
        }
    }

    fun canPlay(music: SleepMusic): Boolean = !music.isPremium || isPremium.value

    suspend fun awaitResolved() {
        isResolved.first { it }
    }
}