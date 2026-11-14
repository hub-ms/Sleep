package com.soundsleeper.app.ui.setting

import com.soundsleeper.app.AppConfig
import com.soundsleeper.app.domain.premium.PremiumGate
import com.soundsleeper.app.domain.repository.BillingRepository
import com.soundsleeper.app.domain.repository.VersionRepository
import com.soundsleeper.app.ui.common.AppScopedScreenModel
import io.github.aakira.napier.Napier
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingViewModel(
    private val appConfig: AppConfig,
    private val versionRepository: VersionRepository,
    private val billingRepository: BillingRepository,
    premiumGate: PremiumGate,
) : AppScopedScreenModel() {

    val isPremium: StateFlow<Boolean> = premiumGate.isPremium
    private val _state = MutableStateFlow(SettingContract.State(appConfig.versionName))
    val state = _state.asStateFlow()
    private val _effect = MutableSharedFlow<SettingContract.Effect>()
    val effect = _effect.asSharedFlow()

    private val _intentChannel = Channel<SettingContract.Intent>(Channel.BUFFERED)

    init {
        modelScope.launch {
            _intentChannel.receiveAsFlow().collect { intent ->
                processIntent(intent)
            }
        }
    }
    fun sendIntent(intent: SettingContract.Intent) {
        modelScope.launch {
            _intentChannel.send(intent)
        }
    }

    private fun processIntent(intent: SettingContract.Intent) {
        when (intent) {
            SettingContract.Intent.CheckLatestVersion -> {
                checkLatestVersion()
            }
            SettingContract.Intent.ClickReview -> {
                modelScope.launch {
                    _effect.emit(
                        SettingContract.Effect.NavigateToReview
                    )
                }
            }
            SettingContract.Intent.ClickSubscribe -> {
                modelScope.launch {
                    _effect.emit(
                        SettingContract.Effect.NavigateToPaywall
                    )
                }
            }
            SettingContract.Intent.ClickManageSubscription -> {
                modelScope.launch {
                    _effect.emit(
                        SettingContract.Effect.NavigateToSubscriptionManage
                    )
                }
            }
            SettingContract.Intent.OpenStorePage -> {
                if (!_state.value.isLatestVersion) {
                    modelScope.launch {
                        _effect.emit(
                            SettingContract.Effect.NavigateToStorePage
                        )
                    }
                }
            }
            SettingContract.Intent.RefreshSubscriptionStatus -> {
                refreshSubscriptionStatus()
            }
        }
    }
    // Play 구독 관리 화면은 외부 브라우저로 열리기 때문에, 거기서 해지/변경한 결과가
    // 서버 웹훅으로 반영된 뒤에도 기기 로컬 캐시(isPremium)는 스스로 갈아타지 않는다.
    // 화면에 다시 들어올 때마다 물어서 캐시를 최신 상태로 맞춘다.
    private fun refreshSubscriptionStatus() {
        modelScope.launch {
            billingRepository.getSubscriptionStatus()
                .onFailure { error ->
                    Napier.w("구독 상태 갱신 실패: ${error.message}")
                }
        }
    }
    private fun checkLatestVersion() {
        modelScope.launch {
            _state.update {
                it.copy(isCheckingVersion = true)
            }

            val latestVersion = versionRepository.getLatestVersion()

            val isLatest =
                latestVersion == null ||
                        latestVersion == appConfig.versionName

            _state.update {
                it.copy(
                    latestVersion = latestVersion,
                    isLatestVersion = isLatest,
                    isCheckingVersion = false
                )
            }
        }
    }
}