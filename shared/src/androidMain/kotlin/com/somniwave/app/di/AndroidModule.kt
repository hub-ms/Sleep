@file:OptIn(InternalVoyagerApi::class)

package com.somniwave.app.di

import io.ktor.client.plugins.HttpTimeout
import com.somniwave.app.data.remote.legal.LegalPagesApi
import android.content.Context
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.ObservableSettings
import com.somniwave.app.data.local.PendingSessionSyncStore
import com.russhwolf.settings.SharedPreferencesSettings
import com.somniwave.app.platform.AndroidSocialAuthService
import com.somniwave.app.AppConfig
import com.somniwave.app.DatabaseHolder
import com.somniwave.app.platform.SleepStageClassifier
import com.somniwave.app.platform.SocialAuthManager
import com.somniwave.app.platform.AndroidAudioSystem
import com.somniwave.app.platform.BedtimeReminderScheduler
import com.somniwave.app.platform.AndroidBedtimeReminderScheduler
import com.somniwave.app.platform.WakeAlarmScheduler
import com.somniwave.app.platform.AndroidWakeAlarmScheduler
import com.somniwave.app.platform.ChatSupportManager
import com.somniwave.app.platform.AndroidChatSupportManager
import com.somniwave.app.platform.AnalyticsTracker
import com.somniwave.app.platform.CrashReporter
import com.somniwave.app.platform.FirebaseAnalyticsTracker
import com.somniwave.app.platform.FirebaseCrashReporter
import com.somniwave.app.platform.DatabaseDriverFactory
import com.somniwave.app.data.local.generated.SleepDatabase
import com.somniwave.app.data.local.repository.AuthRepositoryImpl
import com.somniwave.app.data.local.repository.BillingRepositoryImpl
import com.somniwave.app.data.local.repository.LegalRepositoryImpl
import com.somniwave.app.data.local.repository.SleepMusicRepositoryImpl
import com.somniwave.app.data.local.repository.SleepSessionRepositoryImpl
import com.somniwave.app.data.local.repository.TokenRepositoryImpl
import com.somniwave.app.data.local.repository.VersionRepositoryImpl
import com.somniwave.app.data.remote.api.AuthApi
import com.somniwave.app.data.remote.api.BillingApi
import com.somniwave.app.data.remote.api.LegalApi
import com.somniwave.app.data.remote.api.SleepSessionApi
import com.somniwave.app.data.remote.api.VersionApi
import com.somniwave.app.data.remote.api.AppConfigApi
import com.somniwave.app.platform.PlayBillingManager
import com.somniwave.app.platform.PurchaseIdentityManager
import com.somniwave.app.data.remote.dto.response.AuthInfoResponse
import com.somniwave.app.platform.AesGcmSecureStorage
import com.somniwave.app.platform.AndroidTrackingManager
import com.somniwave.app.platform.AndroidMusicPlayer
import com.somniwave.app.platform.AudioSystem
import com.somniwave.app.platform.MusicPlayer
import org.koin.core.qualifier.named
import com.somniwave.app.platform.SocialAuthService
import com.somniwave.app.util.SleepAnalyzer
import com.somniwave.app.domain.repository.*
import com.somniwave.app.platform.ActiveSessionStore
import com.somniwave.app.util.JwtLocalParser
import com.somniwave.app.platform.SecureStorage
import com.somniwave.app.platform.TrackingManager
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
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaHttpPlugin
import com.somniwave.app.util.qa.QaLog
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
                    // 🐛 버그 수정: bearer 는 처음 loadTokens 한 토큰을 기억해 두고 계속 쓴다. 그래서 계정을 바꿔
                    // 로그인해도(탈퇴 → 다른 계정 로그인 등) 예전 계정 토큰이 실려 나가, 탈퇴 요청이 엉뚱한(이미 탈퇴한)
                    // 계정에 걸리고 지금 계정은 탈퇴되지 않았다 → 다시 로그인하면 안내 없이 바로 들어가졌다.
                    // 토큰 저장소가 메모리 캐시를 두므로 매 요청 다시 읽어도 비용이 없다.
                    cacheTokens = false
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
    single<com.somniwave.app.platform.DeviceIdentity> {
        com.somniwave.app.platform.AndroidDeviceIdentity(
            androidContext(),
            isDebug = appConfig.isDebug,
        )
    }
    single { AuthApi(get(), get()) }
    single { BillingApi(get()) }
    single { SleepSessionApi(get()) }
    single { LegalApi(get()) }
    single { VersionApi(get()) }
    single { AppConfigApi(get()) }

    single { PlayBillingManager(androidContext()) }
    single { PurchaseIdentityManager() }
    single<BillingRepository> { BillingRepositoryImpl(get(), get(), get()) }

    single<TokenRepository> {
        TokenRepositoryImpl(get(), get(), get())
    }
    single<MusicPlayer> { AndroidMusicPlayer() }
    single<AuthRepository> {
        AuthRepositoryImpl(
            get(), get(), get(), get(), get(), get(), get(), get(), get(),
            analytics = get(),
            localProfileStore = get(),
        )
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
            premiumGate = get(),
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
