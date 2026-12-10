package com.somniwave.app.di

import com.somniwave.app.data.remote.api.AppConfigApi
import com.somniwave.app.AppConfig
import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.ObservableSettings
import com.somniwave.app.data.auth.AuthStatusResolver
import com.somniwave.app.data.auth.SessionManager
import com.somniwave.app.data.auth.UserCacheManager
import com.somniwave.app.data.auth.LocalProfileStore
import com.somniwave.app.data.local.dao.UserDao
import com.somniwave.app.data.local.dao.SleepMusicDao
import com.somniwave.app.data.local.dao.SleepSessionDao
import com.somniwave.app.data.local.dao.SleepSettingDao
import com.somniwave.app.data.local.repository.BundledLegalSource
import com.somniwave.app.data.local.repository.LegalCache
import com.somniwave.app.data.local.repository.SleepSettingRepositoryImpl
import com.somniwave.app.data.preferences.AppPreferencesManager
import com.somniwave.app.data.sleep.PredictionHistoryManager
import com.somniwave.app.data.sleep.SleepSessionFactory
import com.somniwave.app.data.sleep.SleepStageTimelineGenerator
import com.somniwave.app.data.sleep.SleepStatisticsCalculator
import com.somniwave.app.domain.premium.PremiumGate
import com.somniwave.app.domain.repository.SleepSettingRepository
import com.somniwave.app.enum_.LegalType
import com.somniwave.app.ui.alarm.AlarmViewModel
import com.somniwave.app.ui.auth.AuthViewModel
import com.somniwave.app.ui.home.HomeViewModel
import com.somniwave.app.ui.music.MusicViewModel
import com.somniwave.app.ui.paywall.PaywallViewModel
import com.somniwave.app.ui.report.ReportViewModel
import com.somniwave.app.ui.tracking.TrackingViewModel
import com.somniwave.app.platform.SensorBridge
import com.somniwave.app.ui.onboarding.PermissionViewModel
import com.somniwave.app.ui.setting.ChatViewModel
import com.somniwave.app.ui.setting.LegalViewModel
import com.somniwave.app.ui.setting.SettingViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import org.koin.dsl.module
import kotlin.time.ExperimentalTime
import com.somniwave.app.platform.PlayBillingManager
import com.somniwave.app.domain.model.BillingPurchaseState

@OptIn(
    ExperimentalSettingsApi::class,
    ExperimentalTime::class,
    ExperimentalCoroutinesApi::class,
)
val sharedModule = module {
    single<SleepSettingRepository> { SleepSettingRepositoryImpl(get()) }
    single { SensorBridge() }

    // ── DAO ──────────────────────────────────────────────────
    single { UserDao(get()) }
    single { SleepMusicDao(get()) }
    single { SleepSessionDao(get()) }
    single { SleepSettingDao(get()) }

    // ── 인증 & 환경설정 ──────────────────────────────────────
    single { AuthStatusResolver() }
    single { UserCacheManager(get(), get()) }
    single { LocalProfileStore(get<ObservableSettings>()) }
    single { SessionManager(get(), get()) }
    single { AppPreferencesManager(get()) }
    single {
        PremiumGate(
            get(),
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
            forcePremium = get<AppConfig>().forcePremium,
        )
    }

    // ── 수면 분석 ─────────────────────────────────────────────
    single { PredictionHistoryManager() }
    single { SleepStatisticsCalculator() }
    single { SleepStageTimelineGenerator() }
    single { SleepSessionFactory() }

    // ── ViewModels ────────────────────────────────────────────
    single { AuthViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), localProfileStore = get(),
        fetchReviewerLoginEnabled = get<AppConfigApi>()::isReviewerLoginEnabled,
    ) }
    single { PermissionViewModel() }
    single { HomeViewModel() }
    single {
        AlarmViewModel(
            get(), get(), get(), get(), get(), get(),
            smartAlarmAvailable = get<AppConfig>().features.smartAlarm,
            isPremium = get<PremiumGate>().isPremium,
        )
    }
    single {
        MusicViewModel(get(), get(), get(), get(), get())
    }
    single { TrackingViewModel(get(), get(), get(), get()) }
    single { ReportViewModel(get(), get(), get(), get(), get()) }
    single { ChatViewModel(get()) }
    single { PaywallViewModel(get(), get(), get(), analytics = get(), premiumFlow = get<PremiumGate>().isPremium) }
    single {
        val playBilling = get<PlayBillingManager>()
        SettingViewModel(
            get(), get(), get(), get(),
            activePlayProductIds = {
                playBilling.queryActivePurchases()
                    .filter { it.state == BillingPurchaseState.PURCHASED }
                    .map { it.productId }
            },
        )
    }

    single { Json { ignoreUnknownKeys = true } }
    single { LegalCache(get<ObservableSettings>(), get()) }
    single { BundledLegalSource(get()) }

    factory { (type: LegalType) -> LegalViewModel(type, get()) }
}
