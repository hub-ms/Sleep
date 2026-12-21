package com.somniwave.app

import com.somniwave.app.data.local.SleepMusicEntity
import com.somniwave.app.data.local.SleepDatabaseFactory
import com.somniwave.app.data.local.generated.SleepDatabase
import com.somniwave.app.domain.model.Alarm
import com.somniwave.app.domain.model.SeedMusic
import com.somniwave.app.enum_.MusicCategory
import com.somniwave.app.platform.DatabaseDriverFactory
import com.somniwave.app.util.ResourceMapper
import com.somniwave.app.resources.Res
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.getString
import kotlin.concurrent.Volatile

/** 앱 전체가 공유하는 SQLDelight DB 싱글톤. 처음 열 때 음악 카탈로그·프리미엄 표시·기본 알람 행을 채운다. */
object DatabaseHolder {

    @Volatile
    private var instance: SleepDatabase? = null

    private val mutex = Mutex()

    // ── 인스턴스 생성 ─────────────────────────────────────────

    suspend fun getInstance(driverFactory: DatabaseDriverFactory): SleepDatabase =
        instance ?: mutex.withLock {
            instance ?: buildDatabase(driverFactory).also { instance = it }
        }

    /** 드라이버를 열고 공통 어댑터로 DB를 만든 뒤 초기 데이터를 채운다. */
    private suspend fun buildDatabase(driverFactory: DatabaseDriverFactory): SleepDatabase {
        val driver = driverFactory.createDriver()
        return SleepDatabaseFactory.create(driver).also {
            val migratedFavorites = collectLegacyFavoriteTargets(it)
            removeRetiredMusic(it)
            prepopulateMusicCatalog(it)
            migratedFavorites.forEach { musicName -> it.sleepMusicEntityQueries.markMusicFavorite(musicName) }
            syncPremiumMusic(it)
            syncMusicCategories(it)
            seedDefaultAlarmIfMissing(it)
        }
    }

    // 🐛 버그 수정: SleepSettingDao.seedDefaultIfMissing() 주석 참고 — updateAlarmTime 등의
    // UPDATE 쿼리가 맞출 alarmId=1 행이 한 번도 없으면 사용자가 바꾼 알람 설정이 DB에
    // 전혀 반영되지 않는다. prepopulateMusicCatalog와 같은 자리에서 앱 시작 시 한 번만
    // 기본값 행을 심어 둔다(이미 있으면 INSERT OR IGNORE라 건드리지 않음).
    private fun seedDefaultAlarmIfMissing(db: SleepDatabase) {
        db.sleepSettingEntityQueries.insertOrIgnoreDefaultAlarm(
            alarmHour = 7,
            alarmMinute = 30,
            isAlarmEnabled = false,
            isSmartAlarmEnabled = false,
            smartAlarmRange = 15,
            sound = Alarm.Sound.DEFAULT,
        )
    }
    private val seedMusic = listOf(
        // 자연음 11곡
        SeedMusic("amazon_jungle_night", MusicCategory.NATURE, isPremium = true),
        SeedMusic("crackling_fire", MusicCategory.NATURE, isPremium = false),
        SeedMusic("forest_drop_rain", MusicCategory.NATURE, isPremium = true),
        SeedMusic("interior_rain_window", MusicCategory.NATURE, isPremium = false),
        SeedMusic("kervijen_creek", MusicCategory.NATURE, isPremium = true),
        SeedMusic("lake_shore_ambience", MusicCategory.NATURE, isPremium = true),
        SeedMusic("night_crickets", MusicCategory.NATURE, isPremium = true),
        SeedMusic("ocean_waves_punta_allen", MusicCategory.NATURE, isPremium = false),
        SeedMusic("tent_rain", MusicCategory.NATURE, isPremium = true),
        SeedMusic("underwater_bubbles", MusicCategory.NATURE, isPremium = true),
        SeedMusic("winter_window_wind", MusicCategory.NATURE, isPremium = true),

        // 일상·ASMR 10곡
        SeedMusic("air_purifier_hum", MusicCategory.DAILY, isPremium = false),
        SeedMusic("airplane_takeoff", MusicCategory.DAILY, isPremium = true),
        SeedMusic("baltimore_harbor_ambience", MusicCategory.DAILY, isPremium = true),
        SeedMusic("blanket_sheets_rustling", MusicCategory.DAILY, isPremium = true),
        SeedMusic("cat_purring_grooming", MusicCategory.DAILY, isPremium = true),
        SeedMusic("electric_fan_contact_mic", MusicCategory.DAILY, isPremium = true),
        SeedMusic("library_ambience", MusicCategory.DAILY, isPremium = true),
        SeedMusic("sleeper_train_cabin", MusicCategory.DAILY, isPremium = false),
        SeedMusic("steps_snow", MusicCategory.DAILY, isPremium = true),
        SeedMusic("writing_with_pen", MusicCategory.DAILY, isPremium = true),

        // 클래식·멜로디 4곡
        SeedMusic("bach_goldberg_aria", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("beethoven_moonlight_sonata", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("satie_gymnopedie_no1", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("swan_saint_saens", MusicCategory.AMBIENT, isPremium = true),
    )

    /** 기존 곡 즐겨찾기를 신규 OGG 카탈로그의 대응 곡으로 이전한다. */
    private fun collectLegacyFavoriteTargets(db: SleepDatabase): Set<String> {
        val replacements = mapOf(
            "flowing_brook_stream" to "kervijen_creek",
            "winter_night_wind" to "winter_window_wind",
            "crackling_campfire" to "crackling_fire",
            "tent_rain_camping" to "tent_rain",
            "rolling_ocean_waves" to "ocean_waves_punta_allen",
            "bamboo_forest_drizzle" to "forest_drop_rain",
            "dawn_lake_water" to "lake_shore_ambience",
            "tropical_rainforest_night" to "amazon_jungle_night",
            "window_rain" to "interior_rain_window",
            "summer_night_cricket" to "night_crickets",
            "air_purifier" to "air_purifier_hum",
            "cat_purring_soft" to "cat_purring_grooming",
            "snow_footsteps" to "steps_snow",
            "dawn_airplane_cabin" to "airplane_takeoff",
            "deep_sea_hull_hum" to "underwater_bubbles",
            "quiet_library_room" to "library_ambience",
            "distant_harbor_horn" to "baltimore_harbor_ambience",
            "soft_electric_fan" to "electric_fan_contact_mic",
            "pen_writing_paper" to "writing_with_pen",
            "blanket_rustling" to "blanket_sheets_rustling",
            "bach_aria_melody" to "bach_goldberg_aria",
            "harp_piano_waltz" to "beethoven_moonlight_sonata",
            "saint_saens_the_swan" to "swan_saint_saens",
            "synth_piano_ambient" to "beethoven_moonlight_sonata",
            "gentle_harp_melody" to "satie_gymnopedie_no1",
            "cosmic_space_ambient" to "underwater_bubbles",
            "chopin_nocturne" to "satie_gymnopedie_no1",
            "brahms_lullaby" to "bach_goldberg_aria",
            "vinyl_crackle" to "crackling_fire",
            "felt_piano_sleep" to "beethoven_moonlight_sonata",
            "clair_de_lune" to "beethoven_moonlight_sonata",
        )
        return db.sleepMusicEntityQueries.getFavoriteMusic().executeAsList()
            .mapNotNull { favorite -> replacements[favorite.musicName] ?: favorite.musicName.takeIf { name -> seedMusic.any { it.musicName == name } } }
            .toSet()
    }

    private val premiumMusicNames: Set<String> =
        seedMusic.filter { it.isPremium }.map { it.musicName }.toSet()
    /** 시드 목록 기준으로 이미 저장된 곡들의 프리미엄 표시를 다시 맞춘다(앱 업데이트로 바뀐 경우 반영). */
    private fun syncPremiumMusic(db: SleepDatabase) {
        db.sleepMusicEntityQueries.markPremiumMusic(premiumMusicNames)
        db.sleepMusicEntityQueries.markFreeMusic(premiumMusicNames)
    }

    /**
     * 시드 목록 기준으로 이미 저장된 곡들의 카테고리(자연/일상/멜로디)를 다시 맞춘다.
     * INSERT OR IGNORE 라서 예전 분류로 들어간 기존 설치에는 시드 변경이 반영되지 않았다
     * (예: 예전 빌드에서 바흐가 자연, 텐트 빗소리·파도가 멜로디로 들어가 있던 기기).
     */
    private fun syncMusicCategories(db: SleepDatabase) {
        db.sleepMusicEntityQueries.transaction {
            seedMusic.forEach { seed ->
                db.sleepMusicEntityQueries.updateMusicCategory(seed.category, seed.musicName)
            }
        }
    }
    /** 신규 카탈로그 25곡에 없는 이전 음원 ID를 제거한다(즐겨찾기는 위 마이그레이션에서 이전). */
    private fun removeRetiredMusic(db: SleepDatabase) {
        db.sleepMusicEntityQueries.deleteMusicNotIn(seedMusic.map { it.musicName })
    }

    /** 신규 OGG 파일과 동일한 ID의 시드 곡을 25개 등록한다. */
    private suspend fun prepopulateMusicCatalog(db: SleepDatabase) {
        seedMusic.forEach { seed ->
            db.sleepMusicEntityQueries.insertOrIgnoreMusic(
                SleepMusicEntity(
                    musicName = seed.musicName,
                    // ⚠ 이 값은 더 이상 화면에 쓰이지 않는다. INSERT OR IGNORE 라서 한 번
                    // 들어간 제목이 영영 그대로이고(= strings.xml 수정이 기존 기기에 반영되지
                    // 않는다) 시드 당시 로케일로 굳어 있어 언어를 바꿔도 음악 제목만 번역되지
                    // 않았다. HomeScreen/CurrentMusicCard 는 그리는 시점에
                    // ResourceMapper.getMusicTitleRes 를 직접 읽는다. 컬럼은 NOT NULL 이라 채운다.
                    title = getString(ResourceMapper.getMusicTitleRes(seed.musicName)),
                    category = seed.category,
                    imageName = seed.musicName,
                    duration = 1800L,
                    volume = 0.7f,
                    isFavorite = false,
                    isPremium = seed.isPremium
                )
            )
        }
    }

}
