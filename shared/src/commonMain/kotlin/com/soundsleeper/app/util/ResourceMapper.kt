package com.soundsleeper.app.util

import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.antique_clock_ticking
import com.soundsleeper.app.resources.desert_sand_wind
import com.soundsleeper.app.resources.glacier_ice_resonance
import com.soundsleeper.app.resources.dry_reed_rustle
import com.soundsleeper.app.resources.night_owl_hooting
import com.soundsleeper.app.resources.dawn_airplane_cabin
import com.soundsleeper.app.resources.deep_sea_hull_hum
import com.soundsleeper.app.resources.quiet_library_room
import com.soundsleeper.app.resources.distant_harbor_horn
import com.soundsleeper.app.resources.soft_electric_fan
import com.soundsleeper.app.resources.pen_writing_paper
import com.soundsleeper.app.resources.slow_heartbeat
import com.soundsleeper.app.resources.handpan_meditation
import com.soundsleeper.app.resources.harmonium_lullaby
import com.soundsleeper.app.resources.gentle_space_drone
import com.soundsleeper.app.resources.nylon_guitar_solo
import com.soundsleeper.app.resources.crystal_glass_resonance
import com.soundsleeper.app.resources.bach_aria_melody
import com.soundsleeper.app.resources.bamboo_forest_drizzle
import com.soundsleeper.app.resources.brahms_lullaby
import com.soundsleeper.app.resources.cat_purring_soft
import com.soundsleeper.app.resources.chopin_nocturne
import com.soundsleeper.app.resources.cosmic_space_ambient
import com.soundsleeper.app.resources.crackling_campfire
import com.soundsleeper.app.resources.dawn_lake_water
import com.soundsleeper.app.resources.flowing_brook_stream
import com.soundsleeper.app.resources.gentle_harp_melody
import com.soundsleeper.app.resources.harp_piano_waltz
import com.soundsleeper.app.resources.ic_music_note
import com.soundsleeper.app.resources.late_night_quiet_cafe
import com.soundsleeper.app.resources.rolling_ocean_waves
import com.soundsleeper.app.resources.roof_rain_sound
import com.soundsleeper.app.resources.saint_saens_the_swan
import com.soundsleeper.app.resources.satie_gymnopedie_no1
import com.soundsleeper.app.resources.sleeper_train_cabin
import com.soundsleeper.app.resources.snow_footsteps
import com.soundsleeper.app.resources.synth_piano_ambient
import com.soundsleeper.app.resources.tent_rain_camping
import com.soundsleeper.app.resources.thunder_and_rain
import com.soundsleeper.app.resources.title_desert_sand_wind
import com.soundsleeper.app.resources.title_glacier_ice_resonance
import com.soundsleeper.app.resources.title_dry_reed_rustle
import com.soundsleeper.app.resources.title_night_owl_hooting
import com.soundsleeper.app.resources.title_dawn_airplane_cabin
import com.soundsleeper.app.resources.title_deep_sea_hull_hum
import com.soundsleeper.app.resources.title_quiet_library_room
import com.soundsleeper.app.resources.title_distant_harbor_horn
import com.soundsleeper.app.resources.title_soft_electric_fan
import com.soundsleeper.app.resources.title_pen_writing_paper
import com.soundsleeper.app.resources.title_slow_heartbeat
import com.soundsleeper.app.resources.title_handpan_meditation
import com.soundsleeper.app.resources.title_harmonium_lullaby
import com.soundsleeper.app.resources.title_gentle_space_drone
import com.soundsleeper.app.resources.title_nylon_guitar_solo
import com.soundsleeper.app.resources.title_crystal_glass_resonance
import com.soundsleeper.app.resources.title_alarm_bird
import com.soundsleeper.app.resources.title_alarm_cricket
import com.soundsleeper.app.resources.title_alarm_piano
import com.soundsleeper.app.resources.title_alarm_upbeat
import com.soundsleeper.app.resources.title_alarm_wave
import com.soundsleeper.app.resources.title_antique_clock_ticking
import com.soundsleeper.app.resources.title_bach_aria_melody
import com.soundsleeper.app.resources.title_bamboo_forest_drizzle
import com.soundsleeper.app.resources.title_brahms_lullaby
import com.soundsleeper.app.resources.title_cat_purring_soft
import com.soundsleeper.app.resources.title_chopin_nocturne
import com.soundsleeper.app.resources.title_cosmic_space_ambient
import com.soundsleeper.app.resources.title_crackling_campfire
import com.soundsleeper.app.resources.title_dawn_lake_water
import com.soundsleeper.app.resources.title_flowing_brook_stream
import com.soundsleeper.app.resources.title_gentle_harp_melody
import com.soundsleeper.app.resources.title_harp_piano_waltz
import com.soundsleeper.app.resources.title_late_night_quiet_cafe
import com.soundsleeper.app.resources.title_rolling_ocean_waves
import com.soundsleeper.app.resources.title_roof_rain_sound
import com.soundsleeper.app.resources.title_saint_saens_the_swan
import com.soundsleeper.app.resources.title_satie_gymnopedie_no1
import com.soundsleeper.app.resources.title_sleeper_train_cabin
import com.soundsleeper.app.resources.title_snow_footsteps
import com.soundsleeper.app.resources.title_synth_piano_ambient
import com.soundsleeper.app.resources.title_tent_rain_camping
import com.soundsleeper.app.resources.title_thunder_and_rain
import com.soundsleeper.app.resources.title_tropical_rainforest_night
import com.soundsleeper.app.resources.title_unknown
import com.soundsleeper.app.resources.title_winter_night_wind
import com.soundsleeper.app.resources.tropical_rainforest_night
import com.soundsleeper.app.resources.winter_night_wind
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

/** 음원 이름(파일 키)을 화면용 제목·이미지 리소스로 바꾸는 표. */
object ResourceMapper {
    /**
     * 수면 음원 이미지 리소스 매핑
     */
    fun getMusicImageRes(imageName: String): DrawableResource {
        val name = imageName.removePrefix("sleep_")
        return when (name) {
            // 🟢 무료 자연음 5종
            "bach_aria_melody" -> Res.drawable.bach_aria_melody
            "sleeper_train_cabin" -> Res.drawable.sleeper_train_cabin
            "flowing_brook_stream" -> Res.drawable.flowing_brook_stream
            "winter_night_wind" -> Res.drawable.winter_night_wind
            "crackling_campfire" -> Res.drawable.crackling_campfire

            // 🟢 무료 멜로디 3종
            "tent_rain_camping" -> Res.drawable.tent_rain_camping
            "harp_piano_waltz" -> Res.drawable.harp_piano_waltz
            "rolling_ocean_waves" -> Res.drawable.rolling_ocean_waves

            // 👑 프리미엄 자연음 14종
            "saint_saens_the_swan" -> Res.drawable.saint_saens_the_swan
            "synth_piano_ambient" -> Res.drawable.synth_piano_ambient
            "bamboo_forest_drizzle" -> Res.drawable.bamboo_forest_drizzle
            "dawn_lake_water" -> Res.drawable.dawn_lake_water
            "snow_footsteps" -> Res.drawable.snow_footsteps
            "cat_purring_soft" -> Res.drawable.cat_purring_soft
            "gentle_harp_melody" -> Res.drawable.gentle_harp_melody
            "cosmic_space_ambient" -> Res.drawable.cosmic_space_ambient
            "tropical_rainforest_night" -> Res.drawable.tropical_rainforest_night
            "thunder_and_rain" -> Res.drawable.thunder_and_rain
            "roof_rain_sound" -> Res.drawable.roof_rain_sound
            "chopin_nocturne" -> Res.drawable.chopin_nocturne
            "late_night_quiet_cafe" -> Res.drawable.late_night_quiet_cafe
            "antique_clock_ticking" -> Res.drawable.antique_clock_ticking

            // 👑 프리미엄 멜로디 2종
            "satie_gymnopedie_no1" -> Res.drawable.satie_gymnopedie_no1
            "brahms_lullaby" -> Res.drawable.brahms_lullaby

            // 🆕 Pond5 추가 16종 (전부 프리미엄)
            "desert_sand_wind" -> Res.drawable.desert_sand_wind
            "glacier_ice_resonance" -> Res.drawable.glacier_ice_resonance
            "dry_reed_rustle" -> Res.drawable.dry_reed_rustle
            "night_owl_hooting" -> Res.drawable.night_owl_hooting
            "dawn_airplane_cabin" -> Res.drawable.dawn_airplane_cabin
            "deep_sea_hull_hum" -> Res.drawable.deep_sea_hull_hum
            "quiet_library_room" -> Res.drawable.quiet_library_room
            "distant_harbor_horn" -> Res.drawable.distant_harbor_horn
            "soft_electric_fan" -> Res.drawable.soft_electric_fan
            "pen_writing_paper" -> Res.drawable.pen_writing_paper
            "slow_heartbeat" -> Res.drawable.slow_heartbeat
            "handpan_meditation" -> Res.drawable.handpan_meditation
            "harmonium_lullaby" -> Res.drawable.harmonium_lullaby
            "gentle_space_drone" -> Res.drawable.gentle_space_drone
            "nylon_guitar_solo" -> Res.drawable.nylon_guitar_solo
            "crystal_glass_resonance" -> Res.drawable.crystal_glass_resonance


            else -> Res.drawable.ic_music_note
        }
    }

    /**
     * 수면 음원 한국어 제목 리소스 매핑
     */
    fun getMusicTitleRes(musicName: String): StringResource {
        val name = musicName.removePrefix("sleep_")
        return when (name) {
            // 🟢 자연 15종(물·바람·비·불·동물·생활 환경음) — 카테고리는 DatabaseHolder.seedMusic 기준
            "sleeper_train_cabin" -> Res.string.title_sleeper_train_cabin
            "flowing_brook_stream" -> Res.string.title_flowing_brook_stream
            "winter_night_wind" -> Res.string.title_winter_night_wind
            "crackling_campfire" -> Res.string.title_crackling_campfire
            "tent_rain_camping" -> Res.string.title_tent_rain_camping
            "rolling_ocean_waves" -> Res.string.title_rolling_ocean_waves
            "bamboo_forest_drizzle" -> Res.string.title_bamboo_forest_drizzle
            "dawn_lake_water" -> Res.string.title_dawn_lake_water
            "snow_footsteps" -> Res.string.title_snow_footsteps
            "cat_purring_soft" -> Res.string.title_cat_purring_soft
            "tropical_rainforest_night" -> Res.string.title_tropical_rainforest_night
            "thunder_and_rain" -> Res.string.title_thunder_and_rain
            "roof_rain_sound" -> Res.string.title_roof_rain_sound
            "late_night_quiet_cafe" -> Res.string.title_late_night_quiet_cafe
            "antique_clock_ticking" -> Res.string.title_antique_clock_ticking

            // 🎵 멜로디 9종(악기·선율·앰비언트)
            "bach_aria_melody" -> Res.string.title_bach_aria_melody
            "harp_piano_waltz" -> Res.string.title_harp_piano_waltz
            "saint_saens_the_swan" -> Res.string.title_saint_saens_the_swan
            "synth_piano_ambient" -> Res.string.title_synth_piano_ambient
            "gentle_harp_melody" -> Res.string.title_gentle_harp_melody
            "cosmic_space_ambient" -> Res.string.title_cosmic_space_ambient
            "chopin_nocturne" -> Res.string.title_chopin_nocturne
            "satie_gymnopedie_no1" -> Res.string.title_satie_gymnopedie_no1
            "brahms_lullaby" -> Res.string.title_brahms_lullaby

            // 🆕 Pond5 추가 16종 (전부 프리미엄)
            "desert_sand_wind" -> Res.string.title_desert_sand_wind
            "glacier_ice_resonance" -> Res.string.title_glacier_ice_resonance
            "dry_reed_rustle" -> Res.string.title_dry_reed_rustle
            "night_owl_hooting" -> Res.string.title_night_owl_hooting
            "dawn_airplane_cabin" -> Res.string.title_dawn_airplane_cabin
            "deep_sea_hull_hum" -> Res.string.title_deep_sea_hull_hum
            "quiet_library_room" -> Res.string.title_quiet_library_room
            "distant_harbor_horn" -> Res.string.title_distant_harbor_horn
            "soft_electric_fan" -> Res.string.title_soft_electric_fan
            "pen_writing_paper" -> Res.string.title_pen_writing_paper
            "slow_heartbeat" -> Res.string.title_slow_heartbeat
            "handpan_meditation" -> Res.string.title_handpan_meditation
            "harmonium_lullaby" -> Res.string.title_harmonium_lullaby
            "gentle_space_drone" -> Res.string.title_gentle_space_drone
            "nylon_guitar_solo" -> Res.string.title_nylon_guitar_solo
            "crystal_glass_resonance" -> Res.string.title_crystal_glass_resonance


            else -> Res.string.title_unknown
        }
    }

    /**
     * 알람음 5종 한국어 제목 리소스 매핑
     */
    fun getAlarmTitleRes(alarmName: String): StringResource {
        return when (alarmName) {
            "bird" -> Res.string.title_alarm_bird
            "cricket" -> Res.string.title_alarm_cricket
            "piano" -> Res.string.title_alarm_piano
            "wave" -> Res.string.title_alarm_wave
            "upbeat" -> Res.string.title_alarm_upbeat
            else -> Res.string.title_unknown
        }
    }
}
