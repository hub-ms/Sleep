package com.soundsleeper.app.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

/**
 * 현재 시각을 주입받을 수 있게 [Clock]을 빈으로 등록한다.
 * 서비스가 `LocalDateTime.now()`를 직접 부르면 쿨다운·유예기간 같은 시간 규칙을 테스트할 수 없어서,
 * 테스트에서는 `Clock.fixed(...)`를 넘긴다.
 */
@Configuration
class TimeConfig {
    /** 서버 기본 타임존의 시스템 시계. */
    @Bean
    fun clock(): Clock = Clock.systemDefaultZone()
}
