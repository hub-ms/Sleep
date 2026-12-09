package com.somniwave.app.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * 얼리버드 가격 정책. [earlyBirdWindow] 는 가입(또는 게스트 시작)부터 얼리버드 오퍼로 결제할 수 있는 시간.
 * QA 에서는 PRICING_EARLY_BIRD_WINDOW=PT5M 처럼 줄여 만료 전환을 확인한다.
 *
 * [earlyBirdEnabled] 를 false 로 두면 얼리버드 혜택 제공을 끝낸 것으로 본다. 새 창을 열지 않고 모두 정가로
 * 안내하며, 개인정보처리방침 제4조 ②에 따라 파기 작업이 기기 식별값 해시(early_bird_devices)를 모두 지운다.
 */
@ConfigurationProperties(prefix = "app.pricing")
data class PricingProperties(
    val earlyBirdWindow: Duration = Duration.ofHours(24),
    val earlyBirdEnabled: Boolean = true,
)
