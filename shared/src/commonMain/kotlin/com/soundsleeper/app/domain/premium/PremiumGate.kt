package com.soundsleeper.app.domain.premium

import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog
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

/** 프리미엄 기능 잠금의 단일 판정 지점. 로그인 상태의 사용자 isPremium을 따른다(서버가 원본). */
class PremiumGate(
    authRepository: AuthRepository,
    scope: CoroutineScope,
) {
    private val _isPremium = MutableStateFlow(false)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    private val _isResolved = MutableStateFlow(false)
    val isResolved: StateFlow<Boolean> = _isResolved.asStateFlow()

    val canCustomizeTimer: Boolean
        get() = isPremium.value

    init {
        scope.launch {
            authRepository.observeAuthStatus()
                .catch { emit(AuthStatus.NotLoggedIn) }
                .collect { status ->
                    val premium = (status as? AuthStatus.LoggedIn)?.user?.isPremium == true
                    if (!_isResolved.value || premium != _isPremium.value) {
                        QaLog.log(QaEvent.PREMIUM_CHANGED, "premium" to premium, "initial" to !_isResolved.value)
                    }
                    _isPremium.value = premium
                    _isResolved.value = true
                }
        }
    }

    /** 무료 곡이거나 프리미엄 사용자면 재생할 수 있다. */
    fun canPlay(music: SleepMusic): Boolean = (!music.isPremium || isPremium.value).also { allowed ->
        if (!allowed) {
            QaLog.log(QaEvent.MUSIC_LOCKED, "music" to music.musicName, "premiumTrack" to music.isPremium, "userPremium" to isPremium.value)
        }
    }

    /** 로그인 상태를 처음 확인할 때까지 기다린다(확인 전에 잠금 판정을 내리지 않으려고). */
    suspend fun awaitResolved() {
        isResolved.first { it }
    }
}