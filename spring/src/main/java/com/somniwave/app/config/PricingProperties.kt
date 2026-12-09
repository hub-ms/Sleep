package com.somniwave.app.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * 얼리버드 가격 정책. [earlyBirdWindow] 는 가입(또는 게스트 시작)부터 얼리버드 오퍼로 결제할 수 있는 시간.
 * QA 에서는 PRICING_EARLY_BIRD_WINDOW=PT5M 처럼 줄여 만료 전환을 확인한다.
 */
@ConfigurationProperties(prefix = "app.pricing")
data class PricingProperties(
    val earlyBirdWindow: Duration = Duration.ofHours(24),
)
