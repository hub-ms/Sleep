package com.soundsleeper.app

import com.soundsleeper.app.config.GoogleOAuthProperties
import com.soundsleeper.app.config.GooglePlayProperties
import com.soundsleeper.app.config.JwtProperties
import com.soundsleeper.app.config.PricingProperties
import com.soundsleeper.app.config.ReviewerProperties
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(
    JwtProperties::class,
    GooglePlayProperties::class,
    PricingProperties::class,
    GoogleOAuthProperties::class,
    ReviewerProperties::class,
)
/** SomniWave 백엔드(Spring Boot) 진입점. 설정 프로퍼티 스캔과 스케줄링(@Scheduled)을 켠다. */
class SleepApplication

/** Spring Boot 애플리케이션을 띄운다. */
fun main(args: Array<String>) {
    runApplication<SleepApplication>(*args)
}
