package com.somniwave.app

import android.app.Application
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.kakao.sdk.common.KakaoSdk
import com.revenuecat.purchases.kmp.LogLevel
import com.revenuecat.purchases.kmp.Purchases
import com.revenuecat.purchases.kmp.PurchasesConfiguration
import com.somniwave.app.android.BuildConfig
import com.somniwave.app.di.androidModule
import com.somniwave.app.di.sharedModule
import com.somniwave.app.android.R
import com.somniwave.app.platform.AndroidContextProvider
import com.somniwave.app.ui.setting.AboutLibrariesRes
import com.somniwave.app.util.AppLogger
import com.somniwave.app.util.qa.QaLog
import com.somniwave.app.platform.QaSystemObserver
import io.github.aakira.napier.Napier
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext.startKoin

/** 앱 시작 시 로거·Crashlytics·카카오 SDK·RevenueCat·Koin을 초기화하는 Application. */
class SleepApp : Application() {
    @Suppress("UnsafeOptInUsageError")
    override fun onCreate() {
        super.onCreate()
        val appConfig = AppConfig(
            baseUrl = BuildConfig.BASE_URL,
            googleOAuthClientId = BuildConfig.GOOGLE_OAUTH_CLIENT_ID,
            kakaoChannelPublicId = BuildConfig.KAKAO_CHANNEL_PUBLIC_ID,
            revenueCatApiKey = BuildConfig.REVENUECAT_API_KEY,
            isDebug = BuildConfig.DEBUG,
            versionName = BuildConfig.VERSION_NAME,
            allowMockModelInRelease = BuildConfig.ALLOW_MOCK_MODEL_RELEASE,
            features = LaunchFeatures(
                smartAlarm = BuildConfig.FEATURE_SMART_ALARM,
            ),
            // release 에서는 FORCE_PREMIUM 이 항상 false 지만, DEBUG 로 한 번 더 막는다.
            forcePremium = BuildConfig.DEBUG && BuildConfig.FORCE_PREMIUM,
        )
        // plant 가 appConfig 보다 먼저 호출되면 isDebug 를 알 수 없어 가드가 불가능하다.
        AppLogger.plant(isDebug = appConfig.isDebug)
        if (appConfig.forcePremium) Napier.w("DEBUG: 프리미엄 강제 활성화(debug.force.premium=false 로 끔)")
        // QA 시나리오 로그(SomniQA): debug 와 -Pqa.log=true 로 만든 내부 테스트 release 에서만 켠다.
        // Log.i 는 proguard 의 -assumenosideeffects(v/d 만 제거) 대상이 아니라 release 에서도 남는다.
        if (BuildConfig.QA_LOG) {
            QaLog.sink = { line -> android.util.Log.i(QaLog.TAG, line) }
            QaSystemObserver.install(this, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong())
        }
        // 디버그 빌드에서 개발자가 테스트하며 던지는 크래시가 콘솔에 섞이지 않도록
        // 릴리즈에서만 수집을 켠다(기본값은 true라 명시적으로 꺼줘야 한다).
        FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = !appConfig.isDebug
        AndroidContextProvider.context = this
        AboutLibrariesRes.rawResId = R.raw.aboutlibraries
        KakaoSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
        // Purchases.configure()는 Purchases.sharedInstance를 쓰는 다른 모든 호출(상품 조회,
        // 구매, 로그인 등)보다 먼저 실행되어야 한다. PlayBillingManager가 Koin 그래프에서
        // 바로 생성될 수 있으므로 startKoin 이전에 호출한다.
        // RevenueCat 대시보드 가입/키 발급 전에는 키가 비어있을 수 있다. 빈 키로 configure를
        // 호출하면 IllegalArgumentException으로 앱이 바로 죽으므로, 키가 없으면 건너뛴다
        // (PlayBillingManager/PurchaseIdentityManager는 Purchases.isConfigured로 이 상태를 감지해
        // 구독 기능만 조용히 비활성화한다).
        if (appConfig.revenueCatApiKey.isNotBlank()) {
            Purchases.logLevel = if (appConfig.isDebug) LogLevel.DEBUG else LogLevel.INFO
            Purchases.configure(PurchasesConfiguration.Builder(appConfig.revenueCatApiKey).build())
        } else {
            Napier.w("RevenueCat API 키가 설정되지 않아 구독 기능이 비활성화됩니다 (local.properties: revenuecat.api.key)")
        }
        startKoin {
            androidContext(this@SleepApp)
            modules(androidModule(appConfig), sharedModule)
        }
        removeRetiredNotificationChannels()
    }

    /**
     * 기능을 없애며 더는 쓰지 않는 알림 채널을 지운다. 예전 빌드를 쓰던 기기의 앱 알림 설정에 빈 항목이 남지 않게 한다.
     * 채널이 없으면 아무 일도 하지 않는다.
     */
    private fun removeRetiredNotificationChannels() {
        runCatching {
            val manager = getSystemService(android.app.NotificationManager::class.java) ?: return
            // 앱 자체 체험 종료 알림(be04cec 에서 제거). 체험 종료 안내는 Google Play 기본 결제 안내에 맡긴다.
            manager.deleteNotificationChannel(RETIRED_TRIAL_REMINDER_CHANNEL_ID)
        }.onFailure { Napier.w("옛 알림 채널 삭제 실패: ${it.message}") }
    }

    private companion object {
        const val RETIRED_TRIAL_REMINDER_CHANNEL_ID = "trial_reminder_channel"
    }
}