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
            removeRetiredMusic(it)
            prepopulateMusicCatalog(it)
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
        // 🟢 자연음 (Nature)
        SeedMusic("flowing_brook_stream", MusicCategory.NATURE, isPremium = false),
        SeedMusic("winter_night_wind", MusicCategory.NATURE, isPremium = false),
        SeedMusic("crackling_campfire", MusicCategory.NATURE, isPremium = false),
        SeedMusic("tent_rain_camping", MusicCategory.NATURE, isPremium = false),
        SeedMusic("rolling_ocean_waves", MusicCategory.NATURE, isPremium = false),
        SeedMusic("bamboo_forest_drizzle", MusicCategory.NATURE, isPremium = true),
        SeedMusic("dawn_lake_water", MusicCategory.NATURE, isPremium = true),
        SeedMusic("tropical_rainforest_night", MusicCategory.NATURE, isPremium = true),
        SeedMusic("thunder_and_rain", MusicCategory.NATURE, isPremium = true),
        SeedMusic("window_rain", MusicCategory.NATURE, isPremium = true),
        SeedMusic("desert_sand_wind", MusicCategory.NATURE, isPremium = true),
        SeedMusic("deep_cave_waterdrop", MusicCategory.NATURE, isPremium = true),
        SeedMusic("dry_reed_rustle", MusicCategory.NATURE, isPremium = true),
        SeedMusic("summer_night_cricket", MusicCategory.NATURE, isPremium = true),

        // 🟢 일상 (Daily) — 기차·카페·시계·고양이처럼 생활 공간의 소리
        SeedMusic("sleeper_train_cabin", MusicCategory.DAILY, isPremium = false),
        SeedMusic("washing_machine", MusicCategory.DAILY, isPremium = true),
        SeedMusic("air_purifier", MusicCategory.DAILY, isPremium = true),
        SeedMusic("cat_purring_soft", MusicCategory.DAILY, isPremium = true),
        SeedMusic("snow_footsteps", MusicCategory.DAILY, isPremium = true),
        SeedMusic("dawn_airplane_cabin", MusicCategory.DAILY, isPremium = true),
        SeedMusic("deep_sea_hull_hum", MusicCategory.DAILY, isPremium = true),
        SeedMusic("quiet_library_room", MusicCategory.DAILY, isPremium = true),
        SeedMusic("distant_harbor_horn", MusicCategory.DAILY, isPremium = true),
        SeedMusic("soft_electric_fan", MusicCategory.DAILY, isPremium = true),
        SeedMusic("pen_writing_paper", MusicCategory.DAILY, isPremium = true),
        SeedMusic("blanket_rustling", MusicCategory.DAILY, isPremium = true),

        // 🟢 멜로디 (Melody / Ambient)
        SeedMusic("bach_aria_melody", MusicCategory.AMBIENT, isPremium = false),
        SeedMusic("harp_piano_waltz", MusicCategory.AMBIENT, isPremium = false),
        SeedMusic("saint_saens_the_swan", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("synth_piano_ambient", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("gentle_harp_melody", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("cosmic_space_ambient", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("chopin_nocturne", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("satie_gymnopedie_no1", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("brahms_lullaby", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("handpan_meditation", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("vinyl_crackle", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("felt_piano_sleep", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("clair_de_lune", MusicCategory.AMBIENT, isPremium = true),
        SeedMusic("crystal_glass_resonance", MusicCategory.AMBIENT, isPremium = true),

    )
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
    /**
     * 시드 목록에서 빠진 곡(12-09 음원 교체로 이름이 바뀐 9곡 등)을 지운다. INSERT OR IGNORE 라서
     * 기존 설치에는 옛 이름 행이 남아, 번들에서 사라진 파일을 가리키는 곡이 목록에 뜬다.
     */
    private fun removeRetiredMusic(db: SleepDatabase) {
        db.sleepMusicEntityQueries.deleteMusicNotIn(seedMusic.map { it.musicName })
    }

    /** 시드 곡을 INSERT OR IGNORE로 넣는다. 음원 파일이 번들에 없는 곡은 건너뛴다. */
    private suspend fun prepopulateMusicCatalog(db: SleepDatabase) {
        seedMusic.forEach { seed ->
            if (!isAssetAvailable(seed.musicName)) return@forEach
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

    /** `files/sleep_<이름>.ogg`가 앱 번들에 있는지. */
    private suspend fun isAssetAvailable(musicName: String): Boolean =
        runCatching { Res.readBytes("files/sleep_$musicName.ogg") }
            .getOrNull()
            ?.isNotEmpty() == true
}
