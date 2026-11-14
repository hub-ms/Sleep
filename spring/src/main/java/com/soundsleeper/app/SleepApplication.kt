package com.soundsleeper.app

import com.soundsleeper.app.config.GooglePlayProperties
import com.soundsleeper.app.config.JwtProperties
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(JwtProperties::class, GooglePlayProperties::class)
class SleepApplication

fun main(args: Array<String>) {
    runApplication<SleepApplication>(*args)
}
