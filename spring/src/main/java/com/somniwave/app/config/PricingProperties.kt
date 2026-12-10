package com.somniwave.app.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * 파운더스 특별가(얼리버드) 정책. [earlyBirdWindow] 는 가입(또는 게스트 시작)부터 특별가 안내를 보여 주는 기간(1년).
 * 가격 자체는 Play base plan 가격(월 4,400 / 연 24,500)이 정하고, 이 창은 배너 노출 여부만 정한다.
 * 정가로 올릴 때는 콘솔에서 기존 구독자 가격을 유지하고 [earlyBirdEnabled] 를 false 로 둔다.
 *
 * [earlyBirdEnabled] 를 false 로 두면 얼리버드 혜택 제공을 끝낸 것으로 본다. 새 창을 열지 않고 모두 정가로
 * 안내하며, 개인정보처리방침 제4조 ②에 따라 파기 작업이 기기 식별값 해시(early_bird_devices)를 모두 지운다.
 */
@ConfigurationProperties(prefix = "app.pricing")
data class PricingProperties(
    val earlyBirdWindow: Duration = Duration.ofDays(365),
    val earlyBirdEnabled: Boolean = true,
)
