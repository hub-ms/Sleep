@file:OptIn(InternalVoyagerApi::class)

package com.soundsleeper.app.di

import io.ktor.client.plugins.HttpTimeout
import com.soundsleeper.app.data.remote.legal.LegalPagesApi
import android.content.Context
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.data.local.PendingSessionSyncStore
import com.russhwolf.settings.SharedPreferencesSettings
import com.soundsleeper.app.platform.AndroidSocialAuthService
import com.soundsleeper.app.AppConfig
import com.soundsleeper.app.DatabaseHolder
import com.soundsleeper.app.platform.SleepStageClassifier
import com.soundsleeper.app.platform.SocialAuthManager
import com.soundsleeper.app.platform.AndroidAudioSystem
import com.soundsleeper.app.platform.BedtimeReminderScheduler
import com.soundsleeper.app.platform.AndroidBedtimeReminderScheduler
import com.soundsleeper.app.platform.AndroidTrialReminderScheduler
import com.soundsleeper.app.platform.TrialReminderScheduler
import com.soundsleeper.app.domain.premium.TrialReminderCoordinator
import com.soundsleeper.app.platform.WakeAlarmScheduler
import com.soundsleeper.app.platform.AndroidWakeAlarmScheduler
import com.soundsleeper.app.platform.ChatSupportManager
import com.soundsleeper.app.platform.AndroidChatSupportManager
import com.soundsleeper.app.platform.AnalyticsTracker
import com.soundsleeper.app.platform.CrashReporter
import com.soundsleeper.app.platform.FirebaseAnalyticsTracker
import com.soundsleeper.app.platform.FirebaseCrashReporter
import com.soundsleeper.app.platform.DatabaseDriverFactory
import com.soundsleeper.app.data.local.generated.SleepDatabase
import com.soundsleeper.app.data.local.repository.AuthRepositoryImpl
import com.soundsleeper.app.data.local.repository.BillingRepositoryImpl
import com.soundsleeper.app.data.local.repository.LegalRepositoryImpl
import com.soundsleeper.app.data.local.repository.SleepAdviceRepositoryImpl
import com.soundsleeper.app.data.local.repository.SleepMusicRepositoryImpl
import com.soundsleeper.app.data.local.repository.SleepSessionRepositoryImpl
import com.soundsleeper.app.data.local.repository.TokenRepositoryImpl
import com.soundsleeper.app.data.local.repository.VersionRepositoryImpl
import com.soundsleeper.app.data.remote.api.AuthApi
import com.soundsleeper.app.data.remote.api.BillingApi
import com.soundsleeper.app.data.remote.api.LegalApi
import com.soundsleeper.app.domain.repository.SleepAdviceRepository
import com.soundsleeper.app.data.remote.api.SleepAdviceApi
import com.soundsleeper.app.data.remote.api.SleepSessionApi
import com.soundsleeper.app.data.remote.api.VersionApi
import com.soundsleeper.app.platform.PlayBillingManager
import com.soundsleeper.app.platform.PurchaseIdentityManager
import com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse
import com.soundsleeper.app.platform.AesGcmSecureStorage
import com.soundsleeper.app.platform.AndroidTrackingManager
import com.soundsleeper.app.platform.AndroidMusicPlayer
import com.soundsleeper.app.platform.AndroidBrainwaveEngine
import com.soundsleeper.app.platform.AndroidMaskingSoundPlayer
import com.soundsleeper.app.platform.MaskingSoundPlayer
import com.soundsleeper.app.platform.BrainwaveEngine
import com.soundsleeper.app.platform.AudioSystem
import com.soundsleeper.app.platform.MusicPlayer
import com.soundsleeper.app.platform.SocialAuthService
import com.soundsleeper.app.util.SleepAnalyzer
import com.soundsleeper.app.domain.repository.*
import com.soundsleeper.app.platform.ActiveSessionStore
import com.soundsleeper.app.util.JwtLocalParser
import com.soundsleeper.app.platform.SecureStorage
import com.soundsleeper.app.platform.TrackingManager
import io.github.aakira.napier.Napier
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.AuthCircuitBreaker
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaHttpPlugin
import com.soundsleeper.app.util.qa.QaLog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.bind
import org.koin.dsl.module
import java.util.concurrent.TimeUnit
import kotlin.time.ExperimentalTime

@UnstableApi
@OptIn(
    ExperimentalTime::class,
    ExperimentalMaterial3Api::class,
    ExperimentalCoroutinesApi::class,
    ExperimentalSettingsApi::class,
)
/**
 * Android 의존성 그래프(Koin): DB·DAO, HTTP 클라이언트·API, 저장소, 플랫폼 서비스, 측정 관리자.
 * [appConfig]의 서버 주소·키·디버그 여부가 여기서 주입된다.
 */
fun androidModule(appConfig: AppConfig) = module {
    single { appConfig }

    // ── 인프라 ──────────────────────────────────────────────
    single<DatabaseDriverFactory> { DatabaseDriverFactory(androidContext()) }

    single<AudioSystem> { AndroidAudioSystem(androidContext()) }

    single<HttpClient> {
        val tokenRepository: TokenRepository = get()

        HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                })
            }
            install(Logging) {
                logger = object : Logger {
                    override fun log(message: String) = Napier.d(message, tag = "Ktor")
                }
                level = if (appConfig.isDebug) LogLevel.BODY else LogLevel.NONE
            }
            // QA 시나리오 로그(SomniQA): method·path·status·ms 만 남긴다. QaLog 가 꺼져 있으면 그냥 통과한다.
            install(QaHttpPlugin)
            install(Auth) {
                bearer {
                    // BearerAuthProvider.addRequestHeaders는 기존 Authorization 헤더를 지우고
                    // access token으로 덮어쓴다. 그리고 이 훅은 markAsRefreshTokenRequest()와
                    // 무관하게(플러그인이 AuthCircuitBreaker를 401 재시도 루프에서만 검사한다)
                    // 모든 요청에 대해 돈다. 그래서 아래 갱신 요청에 실어 보내는 refresh token이
                    // 만료된 access token으로 교체돼 /auth/refresh가 항상 실패했다.
                    // 갱신 요청에서는 플러그인이 헤더를 건드리지 않도록 제외한다.
                    sendWithoutRequest { request ->
                        !request.attributes.contains(AuthCircuitBreaker)
                    }
                    loadTokens {
                        val access = tokenRepository.getAccessToken()
                        val refresh = tokenRepository.getRefreshToken()
                        if (access != null && refresh != null) BearerTokens(access, refresh) else null
                    }
                    refreshTokens {
                        val currentRefresh = tokenRepository.getRefreshToken() ?: run {
                            QaLog.log(QaEvent.TOKEN_REFRESH, "result" to "no_refresh_token")
                            return@refreshTokens null
                        }
                        QaLog.log(QaEvent.TOKEN_REFRESH, "step" to "start", "trigger" to "401")
                        val response = client.post("${appConfig.baseUrl}auth/refresh") {
                            markAsRefreshTokenRequest()
                            header(HttpHeaders.Authorization, "Bearer $currentRefresh")
                        }
                        when {
                            response.status.isSuccess() -> {
                                val body = response.body<AuthInfoResponse>()
                                tokenRepository.saveAccessToken(body.accessToken)
                                tokenRepository.saveRefreshToken(body.refreshToken)
                                QaLog.log(QaEvent.TOKEN_REFRESH, "result" to "ok", "status" to response.status.value)
                                BearerTokens(body.accessToken, body.refreshToken)
                            }
                            // 서버가 refresh token을 거절한 경우에만 세션을 버린다.
                            response.status == HttpStatusCode.Unauthorized ||
                                response.status == HttpStatusCode.BadRequest -> {
                                Napier.w("refresh 거절(${response.status}) → 로컬 세션 정리")
                                QaLog.log(QaEvent.TOKEN_REFRESH, "result" to "rejected", "status" to response.status.value)
                                QaLog.log(QaEvent.SESSION_CLEARED, "reason" to "refresh_rejected", "status" to response.status.value)
                                tokenRepository.clearAccessToken()   // Flow를 트리거해서 상태 전이 유도
                                tokenRepository.clearRefreshToken()
                                null
                            }
                            // 네트워크/서버 장애(502 등)로 토큰까지 버리면 멀쩡한 세션이 날아간다.
                            else -> {
                                Napier.e("refresh 실패(${response.status}) → 세션은 유지")
                                QaLog.log(QaEvent.TOKEN_REFRESH, "result" to "server_error_keep_session", "status" to response.status.value)
                                null
                            }
                        }
                    }
                }
            }
            defaultRequest {
                url(appConfig.baseUrl)
                contentType(ContentType.Application.Json)
            }
            engine {
                config {
                    connectTimeout(15, TimeUnit.SECONDS)
                    readTimeout(15, TimeUnit.SECONDS)
                }
            }
        }
    }
    single { ActiveSessionStore(get<ObservableSettings>()) }
    single<SleepDatabase> {
        runBlocking {
            DatabaseHolder.getInstance(get<DatabaseDriverFactory>())
        }
    }

    single<SocialAuthService> { AndroidSocialAuthService(get()) }
    single { SleepAnalyzer(get()) }
    single { SleepStageClassifier() }


    // ── 보안 & 설정 ─────────────────────────────────────────
    single<SecureStorage> { AesGcmSecureStorage() }
    single<ObservableSettings> {
        SharedPreferencesSettings(
            androidContext().getSharedPreferences("sleepytime_prefs", Context.MODE_PRIVATE)
        )
    }
    single { JwtLocalParser() }


    // ── 플랫폼 서비스 ────────────────────────────────────────
    single<SocialAuthManager> { SocialAuthManager(androidContext(), appConfig.googleOAuthClientId) }
    single<BedtimeReminderScheduler> { AndroidBedtimeReminderScheduler(androidContext()) }
    single<WakeAlarmScheduler> { AndroidWakeAlarmScheduler(androidContext()) }
    single<ChatSupportManager> { AndroidChatSupportManager(androidContext(), appConfig.kakaoChannelPublicId) }
    single<CrashReporter> { FirebaseCrashReporter() }
    single<AnalyticsTracker> { FirebaseAnalyticsTracker(androidContext(), isDebug = appConfig.isDebug) }
    // ── API ─────────────────────────────────────────────────
    single { AuthApi(get()) }
    single { BillingApi(get()) }
    single { SleepAdviceApi(get()) }
    single { SleepSessionApi(get()) }
    single { LegalApi(get()) }
    single { VersionApi(get()) }

    single { PlayBillingManager(androidContext()) }
    single { PurchaseIdentityManager() }
    single<TrialReminderScheduler> { AndroidTrialReminderScheduler(androidContext()) }
    // 출시 범위 스위치(LaunchFeatures.trialReminder). 꺼져 있으면 코디네이터를 아예 등록하지 않는다 —
    // PaywallViewModel·BillingRepositoryImpl 은 null 이면 예약하지 않으므로 알림이 한 번도 걸리지 않는다.
    if (appConfig.features.trialReminder) {
        single { TrialReminderCoordinator(get<ObservableSettings>(), get()) }
    }
    single<BillingRepository> { BillingRepositoryImpl(get(), get(), trialReminder = getOrNull()) }
    single<SleepAdviceRepository> {
        SleepAdviceRepositoryImpl(get(), get(), isAiAdviceEnabled = appConfig.features.aiAdvice)
    }

    single<TokenRepository> {
        TokenRepositoryImpl(get(), get(), get())
    }
    single<MusicPlayer> { AndroidMusicPlayer() }
    single<BrainwaveEngine> { AndroidBrainwaveEngine() }
    single<MaskingSoundPlayer> { AndroidMaskingSoundPlayer() }
    single<AuthRepository> {
        AuthRepositoryImpl(get(), get(), get(), get(), get(), get(), get(), get(), get(), analytics = get())
    }
    single<SleepMusicRepository> {
        SleepMusicRepositoryImpl(get())
    }
    single<SleepSessionRepository> {
        SleepSessionRepositoryImpl(
            get(), get(), get(), get(), get(), get(), get(),
            pendingSync = PendingSessionSyncStore(get<ObservableSettings>()),
        )
    }
    single<VersionRepository> {
        VersionRepositoryImpl(get())
    }

    single<LegalRepository> {
        // GitHub Pages 원문은 인증 플러그인이 없는 전용 클라이언트로 받는다(공용 클라이언트는
        // bearer 토큰을 붙여 외부 도메인에 토큰이 새어 나간다).
        val pagesClient = HttpClient(OkHttp) {
            install(HttpTimeout) {
                requestTimeoutMillis = 5_000
                connectTimeoutMillis = 5_000
            }
            followRedirects = true
        }
        LegalRepositoryImpl(get(), get(), get(), pagesApi = LegalPagesApi(pagesClient))
    }
    single {
        AndroidTrackingManager(
            context = androidContext(),
            classifier = get(),
            sleepSessionRepository = get(),
            sensorBridge = get(),
            musicPlayer = get(),
            activeSessionStore = get(),
            wakeAlarmScheduler = get(),
            sleepAnalyzer = get(),
            sleepSettingRepository = get(),
            audioSystem = get(),
            // 모델 파일(composeResources/files/sleep_model.tflite)이 없을 때 mock 수면단계로 측정을 진행할지.
            // 디버그 빌드는 항상 허용한다. release는 기본적으로 거부해야 하지만,
            // allowMockModelInRelease(local.properties: allow.mock.model.release)가 켜져 있으면
            // 내부테스트 트랙에서도 모델 없이 측정→리포트 흐름을 끝까지 테스트할 수 있게 허용한다 —
            // 이 플래그는 내부테스트 전용이며 정식 출시 빌드 전에는 반드시 꺼야 한다
            // (SleepStageClassifier.mockModeEnabled 의 설명 참고).
            allowMockModel = appConfig.isDebug || appConfig.allowMockModelInRelease,
            smartAlarmAvailable = appConfig.features.smartAlarm,
        )
    } bind TrackingManager::class
}
