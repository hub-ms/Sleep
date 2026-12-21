import com.android.build.api.dsl.ApplicationExtension
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.firebaseCrashlytics)
    alias(libs.plugins.googleServices)
    alias(libs.plugins.aboutLibraries)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun resolveKey(keyName: String, envName: String, defaultValue: String = ""): String {
    return System.getenv(envName)
        ?: System.getenv(envName.uppercase())
        ?: localProperties.getProperty(keyName)
        ?: defaultValue
}

fun resolveBaseUrl(variant: String): String {
    val raw = System.getenv("SERVER_BASE_URL_${variant.uppercase()}")
        ?: System.getenv("SERVER_BASE_URL")
        ?: localProperties.getProperty("server.base.url.$variant")
        ?: localProperties.getProperty("server.base.url")
        ?: ""
    val trimmed = raw.trim()
    return if (trimmed.isEmpty() || trimmed.endsWith("/")) trimmed else "$trimmed/"
}

val debugBaseUrl = resolveBaseUrl("debug").ifEmpty { "http://10.0.2.2:8080/" }
val releaseBaseUrl = resolveBaseUrl("release")

val googleClientId = resolveKey("google.oauth.client.id", "GOOGLE_OAUTH_CLIENT_ID")
val kakaoKey = resolveKey("kakao.native.app.key", "KAKAO_NATIVE_APP_KEY")
val kakaoChannelPublicId = resolveKey("kakao.channel.public.id", "KAKAO_CHANNEL_PUBLIC_ID")
val revenueCatApiKey = resolveKey("revenuecat.api.key", "REVENUECAT_API_KEY")

val allowMockModelRelease = resolveKey("allow.mock.model.release", "ALLOW_MOCK_MODEL_RELEASE", "false")
    .trim()
    .equals("true", ignoreCase = true)

// 출시 기능 킬 스위치. 기본은 켜짐(debug/release 동일)이고, QA·운영 중 문제가 생기면
// local.properties 의 feature.smart.alarm=false 처럼 끄고 다시 빌드한다(코드 수정 불필요).
fun featureFlag(key: String, env: String, default: Boolean = true): Boolean =
    resolveKey(key, env, default.toString()).trim().equals("true", ignoreCase = true)
val featureSmartAlarm = featureFlag("feature.smart.alarm", "FEATURE_SMART_ALARM")

// 디버그 빌드 전용: 결제 없이 프리미엄 화면을 UI 확인하려고 프리미엄을 강제로 켠다(기본 켜짐).
// 무료 화면(잠금·페이월)을 볼 땐 local.properties 에 debug.force.premium=false 후 재빌드.
// release 는 이 값과 무관하게 항상 false 다(아래 defaultConfig).
val debugForcePremium = featureFlag("debug.force.premium", "DEBUG_FORCE_PREMIUM", default = true)

// QA 시나리오 로그(logcat 태그 SomniQA). debug 는 항상 켜고, release 는 내부 테스트 트랙용 빌드에서만
// `-Pqa.log=true`(또는 local.properties qa.log=true / 환경변수 QA_LOG=true)로 켠다.
val qaLogRelease = ((findProperty("qa.log") as String?) ?: resolveKey("qa.log", "QA_LOG", "false"))
    .trim()
    .equals("true", ignoreCase = true)

// Play Console 은 같은 versionCode 를 두 번 받지 않는다. 업로드할 때마다 소스를 고치지 않도록
// local.properties(app.version.code / app.version.name) 또는 환경변수(APP_VERSION_CODE / APP_VERSION_NAME)
// 로 올린다. 값이 없으면 마지막으로 올린 번들 기준값(23 / 1.0.0)을 쓴다.
// -Papp.version.code=33 명령행 속성을 최우선으로 받아 CI/QA 빌드에서도
// 비밀값이 들어 있는 local.properties 를 수정·공유하지 않고 버전을 지정할 수 있다.
val appVersionCode = (
    (findProperty("app.version.code") as String?)
        ?: resolveKey("app.version.code", "APP_VERSION_CODE", "23")
    ).trim().toIntOrNull()
    ?: error("app.version.code 는 정수여야 합니다.")
val appVersionName = resolveKey("app.version.name", "APP_VERSION_NAME", "1.0.0").trim()

// applicationId. 2026-12-02 결정: Play 조직 계정에는 새 앱 com.somniwave.app 으로 출시한다.
// 조직 계정 승인 전 QA 는 기존 앱(내부 테스트)으로 계속하므로 기본값은 기존 ID 이고,
// 프로덕션 번들은 local.properties app.id 또는 환경변수 APP_ID=com.somniwave.app 로 만든다.
// google-services.json 에는 두 패키지 클라이언트가 모두 들어 있다.
val appId = resolveKey("app.id", "APP_ID", "com.somniwave.app").trim()

val releaseStoreFile = file(resolveKey("signing.store.file", "SIGNING_STORE_FILE", "somniwave_release.jks"))
val releaseStorePassword = resolveKey("signing.store.password", "SIGNING_STORE_PASSWORD")
val releaseKeyPassword = resolveKey("signing.key.password", "SIGNING_KEY_PASSWORD")
val releaseKeyAlias = resolveKey("signing.key.alias", "SIGNING_KEY_ALIAS", "somniwave_release")

extensions.configure<ApplicationExtension> {
    namespace = "com.somniwave.app.android"
    compileSdk = 37

    defaultConfig {
        applicationId = appId
        minSdk = 31
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        buildConfigField("String", "GOOGLE_OAUTH_CLIENT_ID", "\"$googleClientId\"")
        buildConfigField("String", "KAKAO_NATIVE_APP_KEY", "\"$kakaoKey\"")
        buildConfigField("String", "KAKAO_CHANNEL_PUBLIC_ID", "\"$kakaoChannelPublicId\"")
        buildConfigField("String", "REVENUECAT_API_KEY", "\"$revenueCatApiKey\"")
        // debug에서는 항상 false 또는 필요에 따라 분리, release만 설정값 반영
        buildConfigField("boolean", "ALLOW_MOCK_MODEL_RELEASE", "false")
        buildConfigField("boolean", "FEATURE_SMART_ALARM", featureSmartAlarm.toString())
        buildConfigField("boolean", "FORCE_PREMIUM", "false")

        manifestPlaceholders["KAKAO_NATIVE_APP_KEY"] = kakaoKey

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            debugSymbolLevel = "SYMBOL_TABLE"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }
    androidResources {
        // TFLite 메모리 매핑(AssetManager.openFd)을 위해 비압축 유지
        noCompress += "tflite"
    }

    signingConfigs {
        create("release") {
            storeFile = releaseStoreFile
            storePassword = releaseStorePassword
            keyPassword = releaseKeyPassword
            keyAlias = releaseKeyAlias
        }
    }

    buildTypes {
        getByName("debug") {
            buildConfigField("String", "BASE_URL", "\"$debugBaseUrl\"")
            buildConfigField("boolean", "QA_LOG", "true")
            buildConfigField("boolean", "FORCE_PREMIUM", debugForcePremium.toString())
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            buildConfigField("String", "BASE_URL", "\"$releaseBaseUrl\"")
            buildConfigField("boolean", "ALLOW_MOCK_MODEL_RELEASE", allowMockModelRelease.toString())
            buildConfigField("boolean", "QA_LOG", qaLogRelease.toString())
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.kotlin_module",
                "/META-INF/versions/**"
            )
        }
    }
}

// Release 빌드 시작 전 운영 환경 필수 값 및 보안 설정 검증 (Configuration Cache 호환)
val isReleaseBuild = gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }
if (isReleaseBuild) {
    require(releaseBaseUrl.isNotBlank()) {
        "release 빌드에는 운영 서버 주소(server.base.url.release 또는 SERVER_BASE_URL_RELEASE)가 필요합니다."
    }
    require(releaseBaseUrl.startsWith("https://")) {
        "운영 서버 주소는 반드시 https:// 로 시작해야 합니다. (현재: $releaseBaseUrl)"
    }
    require(!releaseBaseUrl.contains("localhost") && !releaseBaseUrl.contains("10.0.2.2") && !releaseBaseUrl.contains("ngrok")) {
        "운영 서버 주소에 로컬 또는 터널링(ngrok) 주소가 포함되어 있습니다. (현재: $releaseBaseUrl)"
    }
    require(googleClientId.isNotBlank()) {
        "release 빌드에는 Google OAuth Client ID(google.oauth.client.id)가 필요합니다."
    }
    require(kakaoKey.isNotBlank()) {
        "release 빌드에는 Kakao Native App Key(kakao.native.app.key)가 필요합니다."
    }
    require(kakaoChannelPublicId.isNotBlank()) {
        "release 빌드에는 카카오톡 채널 public ID(kakao.channel.public.id)가 필요합니다 — 없으면 1:1 문의가 열리지 않습니다."
    }
    require(revenueCatApiKey.isNotBlank()) {
        "release 빌드에는 RevenueCat API Key(revenuecat.api.key)가 필요합니다."
    }
    require(releaseStoreFile.exists()) {
        "Release 서명 키스토어 파일을 찾을 수 없습니다: ${releaseStoreFile.absolutePath}"
    }
    require(releaseStorePassword.isNotBlank() && releaseKeyPassword.isNotBlank()) {
        "Release 서명 비밀번호(signing.store.password, signing.key.password)가 설정되지 않았습니다."
    }
    println("[release] applicationId=$appId, versionCode=$appVersionCode, versionName=$appVersionName — Play Console 에 마지막으로 올린 값보다 커야 합니다.")
    if (qaLogRelease) {
        println(
            """

            ⚠⚠⚠ [주의] qa.log=true — QA 시나리오 로그(SomniQA)가 켜진 release 빌드입니다 ⚠⚠⚠
            내부 테스트 트랙 전용입니다. 프로덕션 트랙에는 qa.log 없이 다시 빌드해서 올리세요.

            """.trimIndent()
        )
    }
    if (allowMockModelRelease) {
        require(System.getenv("CI").isNullOrBlank()) {
            "CI 환경에서는 allow.mock.model.release=true 로 release 빌드를 생성할 수 없습니다."
        }
        println(
            """
            
            ⚠⚠⚠ [주의] allow.mock.model.release=true 상태로 release 빌드가 진행됩니다 ⚠⚠⚠
            내부 테스트용 빌드가 아니라면 local.properties 에서 해당 옵션을 제거하세요.
            
            """.trimIndent()
        )
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.koin.android)
    implementation(libs.kakao.v2.user)
    implementation(libs.firebase.crashlytics)
    implementation(libs.revenuecat.purchases.kmp.core)
}

aboutLibraries {
    collect {
        includePlatform.set(true)
    }
}
