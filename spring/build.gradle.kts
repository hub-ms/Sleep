import org.gradle.language.jvm.tasks.ProcessResources
import org.springframework.boot.gradle.tasks.bundling.BootJar

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSpring)
    alias(libs.plugins.kotlinJpa)
    alias(libs.plugins.springBoot)
    alias(libs.plugins.springDependencyManagement)
}

dependencies {
    // shared 의 JVM 변형만 받으므로 androidMain 의존성(media3, koin-android 등)은 원래 딸려 오지 않는다.
    implementation(project(":shared"))

    implementation(libs.jackson.module.kotlin)
    implementation(libs.jjwt.api)
    runtimeOnly(libs.jjwt.impl)
    runtimeOnly(libs.jjwt.jackson)
    implementation(libs.spring.boot.starter.web)
    // 플랫폼 헬스체크(/actuator/health). 없어서 로드밸런서가 찔러 볼 엔드포인트가 하나도 없었다.
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.kotlin.reflect)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.security)
    implementation(libs.spring.boot.starter.data.redis)
    implementation(libs.kotlinx.datetime)
    // @Serializable 응답을 내보내는 Json 설정(KotlinxJsonConfig). 런타임엔 shared 로 이미 들어오지만 컴파일용으로 명시한다.
    implementation(libs.kotlinx.serialization.json)

    // Google Play 서버사이드 구독 검증 (Android Publisher API) + RTDN(Pub/Sub) OIDC 토큰 검증
    implementation(libs.google.api.services.androidpublisher)
    implementation(libs.google.auth.library.oauth2.http)
    implementation(libs.google.api.client)

    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.starter.test) {
        exclude(group = "org.junit.vintage", module = "junit-vintage-engine")
    }
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.mockito.kotlin)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// 약관·개인정보처리방침 JSON 은 앱 번들본이 유일한 원본이다.
//
// 서버가 자기 복사본을 따로 들고 있으면 개정 때 한쪽만 고쳐져 조용히 벌어진다. 실제로
// privacy.json 의 문의 이메일이 번들본만 오타("privacy@dsoundsleeper.app")인 채 벌어져
// 있었는데, version 이 양쪽 다 같아서 LegalRepositoryImpl 의 버전 비교로도 걸러지지
// 않았다. 빌드 때 원본에서 그대로 가져와 드리프트 자체를 불가능하게 만든다.
//
// LegalService 는 생성자에서 두 문서를 즉시 읽으므로, 이 복사가 빠지면 404 가 아니라
// 스프링 컨텍스트 기동 실패로 드러난다.
tasks.named<ProcessResources>("processResources") {
    from(project(":shared").file("src/commonMain/composeResources/files")) {
        include("terms.json", "privacy.json")
        into("legal")
    }
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

tasks.register<JavaExec>("runSpringApp") {
    group = "application"
    description = "Runs the main Kotlin/Spring application"

    val main = sourceSets.main.get()
    classpath = main.runtimeClasspath
    mainClass.set("com.somniwave.app.SleepApplicationKt")
    standardInput = System.`in`
}

tasks.withType<BootJar>().configureEach {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
