package com.somniwave.app.util

import com.somniwave.app.resources.Res
import com.somniwave.app.resources.air_purifier
import com.somniwave.app.resources.bach_aria_melody
import com.somniwave.app.resources.bamboo_forest_drizzle
import com.somniwave.app.resources.blanket_rustling
import com.somniwave.app.resources.cat_purring_soft
import com.somniwave.app.resources.clair_de_lune
import com.somniwave.app.resources.crackling_campfire
import com.somniwave.app.resources.dawn_airplane_cabin
import com.somniwave.app.resources.dawn_lake_water
import com.somniwave.app.resources.deep_sea_hull_hum
import com.somniwave.app.resources.distant_harbor_horn
import com.somniwave.app.resources.flowing_brook_stream
import com.somniwave.app.resources.ic_music
import com.somniwave.app.resources.pen_writing_paper
import com.somniwave.app.resources.quiet_library_room
import com.somniwave.app.resources.rolling_ocean_waves
import com.somniwave.app.resources.saint_saens_the_swan
import com.somniwave.app.resources.satie_gymnopedie_no1
import com.somniwave.app.resources.sleeper_train_cabin
import com.somniwave.app.resources.snow_footsteps
import com.somniwave.app.resources.soft_electric_fan
import com.somniwave.app.resources.summer_night_cricket
import com.somniwave.app.resources.tent_rain_camping
import com.somniwave.app.resources.title_air_purifier_hum
import com.somniwave.app.resources.title_airplane_takeoff
import com.somniwave.app.resources.title_alarm_bronze_tower
import com.somniwave.app.resources.title_alarm_celesta_steps
import com.somniwave.app.resources.title_alarm_crystal_signal
import com.somniwave.app.resources.title_alarm_harmonic_cascade
import com.somniwave.app.resources.title_alarm_rising_marimba
import com.somniwave.app.resources.title_alarm_soft_digital
import com.somniwave.app.resources.title_alarm_warm_horn
import com.somniwave.app.resources.title_amazon_jungle_night
import com.somniwave.app.resources.title_bach_goldberg_aria
import com.somniwave.app.resources.title_baltimore_harbor_ambience
import com.somniwave.app.resources.title_beethoven_moonlight_sonata
import com.somniwave.app.resources.title_blanket_sheets_rustling
import com.somniwave.app.resources.title_cat_purring_grooming
import com.somniwave.app.resources.title_crackling_fire
import com.somniwave.app.resources.title_electric_fan_contact_mic
import com.somniwave.app.resources.title_forest_drop_rain
import com.somniwave.app.resources.title_interior_rain_window
import com.somniwave.app.resources.title_kervijen_creek
import com.somniwave.app.resources.title_lake_shore_ambience
import com.somniwave.app.resources.title_library_ambience
import com.somniwave.app.resources.title_night_crickets
import com.somniwave.app.resources.title_ocean_waves_punta_allen
import com.somniwave.app.resources.title_satie_gymnopedie_no1
import com.somniwave.app.resources.title_sleeper_train_cabin
import com.somniwave.app.resources.title_steps_snow
import com.somniwave.app.resources.title_swan_saint_saens
import com.somniwave.app.resources.title_tent_rain
import com.somniwave.app.resources.title_underwater_bubbles
import com.somniwave.app.resources.title_unknown
import com.somniwave.app.resources.title_winter_window_wind
import com.somniwave.app.resources.title_writing_with_pen
import com.somniwave.app.resources.tropical_rainforest_night
import com.somniwave.app.resources.window_rain
import com.somniwave.app.resources.winter_night_wind
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

/** 신규 25곡·알람 7곡의 파일 ID를 화면 이미지와 한국어 제목으로 연결한다. */
object ResourceMapper {
    fun getMusicImageRes(imageName: String): DrawableResource = when (imageName.removePrefix("sleep_")) {
        "air_purifier_hum" -> Res.drawable.air_purifier
        "airplane_takeoff" -> Res.drawable.dawn_airplane_cabin
        "amazon_jungle_night" -> Res.drawable.tropical_rainforest_night
        "bach_goldberg_aria" -> Res.drawable.bach_aria_melody
        "baltimore_harbor_ambience" -> Res.drawable.distant_harbor_horn
        "beethoven_moonlight_sonata" -> Res.drawable.clair_de_lune
        "blanket_sheets_rustling" -> Res.drawable.blanket_rustling
        "cat_purring_grooming" -> Res.drawable.cat_purring_soft
        "crackling_fire" -> Res.drawable.crackling_campfire
        "electric_fan_contact_mic" -> Res.drawable.soft_electric_fan
        "forest_drop_rain" -> Res.drawable.bamboo_forest_drizzle
        "interior_rain_window" -> Res.drawable.window_rain
        "kervijen_creek" -> Res.drawable.flowing_brook_stream
        "lake_shore_ambience" -> Res.drawable.dawn_lake_water
        "library_ambience" -> Res.drawable.quiet_library_room
        "night_crickets" -> Res.drawable.summer_night_cricket
        "ocean_waves_punta_allen" -> Res.drawable.rolling_ocean_waves
        "satie_gymnopedie_no1" -> Res.drawable.satie_gymnopedie_no1
        "sleeper_train_cabin" -> Res.drawable.sleeper_train_cabin
        "steps_snow" -> Res.drawable.snow_footsteps
        "swan_saint_saens" -> Res.drawable.saint_saens_the_swan
        "tent_rain" -> Res.drawable.tent_rain_camping
        "underwater_bubbles" -> Res.drawable.deep_sea_hull_hum
        "winter_window_wind" -> Res.drawable.winter_night_wind
        "writing_with_pen" -> Res.drawable.pen_writing_paper
        else -> Res.drawable.ic_music
    }

    fun getMusicTitleRes(musicName: String): StringResource = when (musicName.removePrefix("sleep_")) {
        "air_purifier_hum" -> Res.string.title_air_purifier_hum
        "airplane_takeoff" -> Res.string.title_airplane_takeoff
        "amazon_jungle_night" -> Res.string.title_amazon_jungle_night
        "bach_goldberg_aria" -> Res.string.title_bach_goldberg_aria
        "baltimore_harbor_ambience" -> Res.string.title_baltimore_harbor_ambience
        "beethoven_moonlight_sonata" -> Res.string.title_beethoven_moonlight_sonata
        "blanket_sheets_rustling" -> Res.string.title_blanket_sheets_rustling
        "cat_purring_grooming" -> Res.string.title_cat_purring_grooming
        "crackling_fire" -> Res.string.title_crackling_fire
        "electric_fan_contact_mic" -> Res.string.title_electric_fan_contact_mic
        "forest_drop_rain" -> Res.string.title_forest_drop_rain
        "interior_rain_window" -> Res.string.title_interior_rain_window
        "kervijen_creek" -> Res.string.title_kervijen_creek
        "lake_shore_ambience" -> Res.string.title_lake_shore_ambience
        "library_ambience" -> Res.string.title_library_ambience
        "night_crickets" -> Res.string.title_night_crickets
        "ocean_waves_punta_allen" -> Res.string.title_ocean_waves_punta_allen
        "satie_gymnopedie_no1" -> Res.string.title_satie_gymnopedie_no1
        "sleeper_train_cabin" -> Res.string.title_sleeper_train_cabin
        "steps_snow" -> Res.string.title_steps_snow
        "swan_saint_saens" -> Res.string.title_swan_saint_saens
        "tent_rain" -> Res.string.title_tent_rain
        "underwater_bubbles" -> Res.string.title_underwater_bubbles
        "winter_window_wind" -> Res.string.title_winter_window_wind
        "writing_with_pen" -> Res.string.title_writing_with_pen
        else -> Res.string.title_unknown
    }

    fun getAlarmTitleRes(alarmName: String): StringResource = when (alarmName) {
        "alarm_bronze_tower" -> Res.string.title_alarm_bronze_tower
        "alarm_celesta_steps" -> Res.string.title_alarm_celesta_steps
        "alarm_crystal_signal" -> Res.string.title_alarm_crystal_signal
        "alarm_harmonic_cascade" -> Res.string.title_alarm_harmonic_cascade
        "alarm_rising_marimba" -> Res.string.title_alarm_rising_marimba
        "alarm_soft_digital" -> Res.string.title_alarm_soft_digital
        "alarm_warm_horn" -> Res.string.title_alarm_warm_horn
        else -> Res.string.title_unknown
    }
}
