package com.somniwave.app.config

import kotlinx.serialization.json.Json
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * `@Serializable` 응답(shared DTO)은 Spring Boot 가 kotlinx.serialization 으로 내보낸다.
 * 따로 [Json] 빈이 없으면 기본 설정(encodeDefaults=false)이라, 값이 기본값과 같은 필드가 응답에서 빠진다
 * — 예: 게스트 `trialEligible=true`, 무료 회원 `isPremium=false`·`status="NONE"`.
 * 앱은 빠진 필드를 기본값으로 읽어 동작은 같지만, QA·운영에서 응답만 보고 값을 확인할 수 없어서 항상 내보낸다.
 * Boot 의 KotlinSerializationHttpMessageConvertersConfiguration 이 이 빈으로 변환기를 만든다.
 * 요청 해석(ignoreUnknownKeys 등)은 기본값 그대로 둔다.
 */
@Configuration
class KotlinxJsonConfig {

    @Bean
    fun kotlinxJson(): Json = Json { encodeDefaults = true }
}
