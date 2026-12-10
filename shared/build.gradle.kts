import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqlDelight)
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.somniwave.app.resources"
    generateResClass = auto
}

kotlin {
    // androidTarget()을 호출하지 않는다. com.android.kotlin.multiplatform.library 플러그인의
    // 아래 android { } 블록이 android 타깃을 직접 만든다(둘을 같이 쓰면 중복 등록이 된다).
    jvm()
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
    android {
        namespace = "com.somniwave.app"
        compileSdk = 37
        minSdk = 31

        // 기본값이 false다. 켜지 않으면 src/androidMain/res가 AAR에 들어가지 않아
        // :androidApp 매니페스트의 @style/Theme.SomnioTune 등이 해석되지 않는다.
        androidResources {
            enable = true
        }

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }

        withHostTest {
            isIncludeAndroidResources = true
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.components.resources)
            implementation(libs.compottie)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.ktor.client.auth)

            implementation(libs.benasher44.uuid)

            // 네트워크
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.logging)
            implementation(libs.ktor.serialization.kotlinx.json)

            // 코루틴 & 직렬화
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)

            // KMP 공통 의존성
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.multiplatform.settings)
            implementation(libs.multiplatform.settings.coroutines)
            api(libs.napier)

            implementation(libs.voyager.screenmodel)
            implementation(libs.voyager.koin)
            implementation(libs.voyager.navigator)
            implementation(libs.sqldelight.coroutines.extensions)


            implementation(project.dependencies.platform(libs.firebase.bom))
            implementation(libs.aboutlibraries.compose)
        }
        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)

            implementation(libs.koin.android)
            implementation(libs.kotlinx.coroutines.android)

            implementation(libs.androidx.media3.exoplayer)
            implementation(libs.androidx.media3.common)

            implementation(libs.ktor.client.okhttp)

            implementation(libs.androidx.activity.compose)
            // 앱 내 언어 전환(AppCompatDelegate.setApplicationLocales)에 필요하다.
            implementation(libs.androidx.appcompat)

            implementation(libs.tensorflow.lite)

            implementation(libs.googleid)
            // 🐛 버그 수정: 이게 없으면 API 34 미만 기기의 CredentialManager.getCredential()이
            // GetCredentialProviderConfigurationException으로 바로 실패한다(구글 로그인을
            // 눌러도 반응이 없던 원인 중 하나).
            implementation(libs.androidx.credentials.play.services.auth)
            implementation(libs.kakao.v2.user)
            // 1:1 문의를 카카오톡 채널 채팅방으로 바로 연다(TalkApiClient.chatChannel).
            implementation(libs.kakao.v2.talk)
            implementation(libs.firebase.crashlytics)
            // 가입·구독 퍼널 이벤트(AnalyticsTracker). 버전은 commonMain 의 firebase-bom 이 정한다.
            implementation(libs.firebase.analytics)
            implementation(libs.billing.ktx)
            implementation(libs.play.review)
            implementation(libs.revenuecat.purchases.kmp.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.multiplatform.settings.test)
        }
        val jvmTest by getting {
            dependencies {
                // 🐛 버그 수정: ViewModel이 쓰는 Compose Resources의 getString()이 데스크톱
                // (jvm) 타겟에서 시스템 테마(라이트/다크) 판별을 위해 skiko 네이티브 라이브러리를
                // 로드하는데, 이 네이티브 런타임 아티팩트가 빠져 있어 getString()을 거치는 모든
                // ViewModel 테스트(로그인 실패 메시지, 탈퇴 안내, 페이월 에러 메시지 등)가
                // LibraryLoadException으로 실패했다. skiko 버전은 resolved classpath(0.150.1)와
                // 맞춰 둔다 — Compose Multiplatform 버전을 올리면 이 버전도 같이 올려야 한다.
                runtimeOnly("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:0.150.1")
                // Repository 단위 테스트: 실제 DAO 를 인메모리 SQLite 로, 실제 API 클래스를 MockEngine 으로 돌린다.
                implementation(libs.sqldelight.sqlite.driver)
                implementation(libs.ktor.client.mock)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.kotlinx.json)
            }
        }
    }
}

// 🐛 버그 수정: 위 skiko 런타임을 추가해도, 테스트 JVM이 "headless"임을 모르면
// getString()의 시스템 테마 판별(SystemTheme.awt.kt)이 실제 디스플레이를 찾으려다 비결정적으로
// 멈추거나 지연됐다(결과적으로 ViewModel의 getString() 경로 이후 state 업데이트가 테스트
// 타임아웃 안에 끝나지 않아 간헐적으로 실패). java.awt.headless=true를 명시해 AWT가 바로
// 헤드리스 기본값으로 처리하게 한다.
tasks.withType<Test>().configureEach {
    systemProperty("java.awt.headless", "true")
}

sqldelight {
    databases {
        create("SleepDatabase") {
            packageName.set("com.somniwave.app.data.local.generated")
        }
    }
}
