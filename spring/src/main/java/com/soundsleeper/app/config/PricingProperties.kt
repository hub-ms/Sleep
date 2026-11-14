package com.soundsleeper.app.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Instant

/**
 * [legacyCutoffAt] 이전에 가입한(또는 그 시각까지 구독 이력이 있는) 유저는 구가를 유지한다.
 * 비어 있으면(아직 신가 전환 전) 전부 구가 대상으로 취급해 기존 동작과 같다 — 운영에서
 * PRICING_LEGACY_CUTOFF_AT 을 실제로 설정해야 신가 분기가 시작된다.
 */
@ConfigurationProperties(prefix = "app.pricing")
data class PricingProperties(
    val legacyCutoffAt: Instant? = null,
)
