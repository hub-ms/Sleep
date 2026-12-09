package com.somniwave.app.ui.setting

import com.somniwave.app.util.AppVersion
import com.somniwave.app.AppConfig
import com.somniwave.app.domain.premium.PremiumGate
import com.somniwave.app.domain.repository.BillingRepository
import com.somniwave.app.domain.repository.VersionRepository
import com.somniwave.app.ui.common.AppScopedScreenModel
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

/** 마이페이지 ViewModel: 버전 확인, 구독 상태 새로고침, 외부 페이지 이동. */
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
    /** 화면 동작을 받아 순서대로 처리한다. */
    fun sendIntent(intent: SettingContract.Intent) {
        modelScope.launch {
            _intentChannel.send(intent)
        }
    }

    /** 인텐트 하나를 처리한다. */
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
                    // 상품 ID 를 붙여야 Play 가 구독 목록이 아니라 이 앱의 구독 상세를 연다.
                    val productId = billingRepository.getSubscriptionStatus().getOrNull()?.productId
                    _effect.emit(
                        SettingContract.Effect.NavigateToSubscriptionManage(productId)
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
            is SettingContract.Intent.LoadEarlyBirdStatus -> {
                loadEarlyBirdStatus(intent.isGuest)
            }
            SettingContract.Intent.EarlyBirdExpired -> {
                _state.update { it.copy(earlyBird = null) }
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
    /** 얼리버드 창을 읽는다. 조회에 실패하면 배너를 내린다(약속은 확인된 경우에만). */
    private fun loadEarlyBirdStatus(isGuest: Boolean) {
        modelScope.launch {
            val offer = billingRepository.getEarlyBird(isGuest)
                .onFailure { Napier.w("얼리버드 조회 실패: ${it.message}") }
                .getOrNull()
            _state.update { it.copy(earlyBird = offer) }
        }
    }

    /** 서버 최신 버전과 앱 버전을 숫자 단위로 비교한다. 조회에 실패하면 최신으로 본다. */
    private fun checkLatestVersion() {
        modelScope.launch {
            _state.update {
                it.copy(isCheckingVersion = true)
            }

            val latestVersion = versionRepository.getLatestVersion()

            // 문자열이 같은지만 보면 앱이 서버 값보다 새 버전일 때도 "업데이트 가능"이 떴다.
            val isLatest = !AppVersion.isUpdateAvailable(latestVersion, appConfig.versionName)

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