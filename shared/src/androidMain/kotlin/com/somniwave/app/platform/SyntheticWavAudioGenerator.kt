package com.somniwave.app.platform

import android.content.Context
import android.os.Looper
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * 외부 녹음 파일이나 샘플을 사용하지 않고 수식 기반 신호 합성으로 PCM WAV를 만든다.
 *
 * 생성된 파일은 앱 전용 cacheDir/synthetic_audio_v1 에 저장하고 ExoPlayer가 file:// URI로 재생한다.
 * 첫 재생 시에만 생성하며, 이후에는 파일 크기를 검사한 뒤 캐시 파일을 재사용한다.
 *
 * 자연음/ASMR은 핑크·브라운 노이즈, 저주파 발진, 진폭 변조, 짧은 합성 트랜지언트를 조합한
 * '수면용 사운드스케이프'다. 실제 자연·생활 환경을 녹음한 것과 동일한 사실적 재현물은 아니다.
 * 멜로디는 기존 클래식 곡을 편곡·복제하지 않는 독립적인 음계/화음 패턴으로 생성한다.
 */
internal object SyntheticWavAudioGenerator {
    private const val SAMPLE_RATE = 24_000
    private const val CHANNELS = 1
    private const val BITS_PER_SAMPLE = 16
    private const val BYTES_PER_FRAME = CHANNELS * (BITS_PER_SAMPLE / 8)
    private const val BLOCK_FRAMES = 8_192
    private const val CACHE_DIR = "synthetic_audio_v1"

    private enum class Kind { NATURE, DAILY, MELODY, ALARM }

    // 실제 앱 DB의 SeedMusic 목록과 일치하는 35개 수면 음원.
    private val sleepKinds = mapOf(
        // 자연음: 최소 60초
        "flowing_brook_stream" to Kind.NATURE,
        "winter_night_wind" to Kind.NATURE,
        "crackling_campfire" to Kind.NATURE,
        "tent_rain_camping" to Kind.NATURE,
        "rolling_ocean_waves" to Kind.NATURE,
        "bamboo_forest_drizzle" to Kind.NATURE,
        "dawn_lake_water" to Kind.NATURE,
        "tropical_rainforest_night" to Kind.NATURE,
        "window_rain" to Kind.NATURE,
        "desert_sand_wind" to Kind.NATURE,
        "dry_reed_rustle" to Kind.NATURE,
        "summer_night_cricket" to Kind.NATURE,

        // 일상/ASMR: 최소 30초
        "sleeper_train_cabin" to Kind.DAILY,
        "air_purifier" to Kind.DAILY,
        "cat_purring_soft" to Kind.DAILY,
        "snow_footsteps" to Kind.DAILY,
        "dawn_airplane_cabin" to Kind.DAILY,
        "deep_sea_hull_hum" to Kind.DAILY,
        "quiet_library_room" to Kind.DAILY,
        "distant_harbor_horn" to Kind.DAILY,
        "soft_electric_fan" to Kind.DAILY,
        "pen_writing_paper" to Kind.DAILY,
        "blanket_rustling" to Kind.DAILY,

        // 멜로디/앰비언트: 최소 180초. 작곡가의 기존 작품을 재현하지 않는 새 패턴.
        "bach_aria_melody" to Kind.MELODY,
        "harp_piano_waltz" to Kind.MELODY,
        "saint_saens_the_swan" to Kind.MELODY,
        "synth_piano_ambient" to Kind.MELODY,
        "gentle_harp_melody" to Kind.MELODY,
        "cosmic_space_ambient" to Kind.MELODY,
        "chopin_nocturne" to Kind.MELODY,
        "satie_gymnopedie_no1" to Kind.MELODY,
        "brahms_lullaby" to Kind.MELODY,
        "vinyl_crackle" to Kind.MELODY,
        "felt_piano_sleep" to Kind.MELODY,
        "clair_de_lune" to Kind.MELODY,
    )

    private val alarmIds = setOf("bird", "cricket", "piano", "wave", "upbeat")

    fun supportsSleepMusic(musicName: String): Boolean = musicName in sleepKinds

    fun supportsSound(musicName: String, type: SoundType): Boolean = when (type) {
        SoundType.SLEEP -> supportsSleepMusic(musicName)
        SoundType.ALARM -> musicName in alarmIds
    }

    /** 이 함수는 파일 I/O와 수백만 샘플 계산을 수행하므로 Dispatchers.IO에서만 호출한다. */
    @Throws(IOException::class, IllegalArgumentException::class)
    fun getOrCreate(context: Context, musicName: String, type: SoundType): File {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "WAV 합성은 메인 스레드에서 실행할 수 없습니다. Dispatchers.IO를 사용하세요."
        }
        require(supportsSound(musicName, type)) { "지원하지 않는 합성 음원: ${type.name}/$musicName" }

        val kind = if (type == SoundType.ALARM) Kind.ALARM else sleepKinds.getValue(musicName)
        val seconds = durationSeconds(kind)
        val expectedLength = 44L + seconds.toLong() * SAMPLE_RATE * BYTES_PER_FRAME
        val directory = File(context.applicationContext.cacheDir, CACHE_DIR)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("합성 음원 캐시 디렉터리를 만들 수 없습니다: ${directory.absolutePath}")
        }

        val prefix = if (type == SoundType.ALARM) "alarm_" else "sleep_"
        val output = File(directory, "$prefix$musicName.wav")
        synchronized(cacheLock) {
            if (output.isFile && output.length() == expectedLength) return output
            val temporary = File(directory, "$prefix$musicName.wav.tmp")
            temporary.delete()
            try {
                writeWav(temporary, musicName, kind, seconds)
                if (output.exists() && !output.delete()) {
                    throw IOException("이전 합성 음원을 교체할 수 없습니다: ${output.name}")
                }
                if (!temporary.renameTo(output)) {
                    throw IOException("합성 WAV 파일을 최종 경로로 이동하지 못했습니다: ${output.name}")
                }
            } catch (error: Throwable) {
                temporary.delete()
                throw error
            }
        }
        if (!output.isFile || output.length() != expectedLength) {
            throw IOException("생성된 WAV 파일 검증에 실패했습니다: ${output.absolutePath}")
        }
        return output
    }

    private val cacheLock = Any()

    private fun durationSeconds(kind: Kind): Int = when (kind) {
        Kind.NATURE -> 60
        Kind.DAILY -> 45
        Kind.MELODY -> 180
        Kind.ALARM -> 20
    }

    private fun writeWav(file: File, id: String, kind: Kind, durationSeconds: Int) {
        val frames = durationSeconds * SAMPLE_RATE
        val dataBytes = frames * BYTES_PER_FRAME
        val noise = NoiseState(seed = id.hashCode().toLong() * 31L + kind.ordinal)
        val buffer = ByteArray(BLOCK_FRAMES * BYTES_PER_FRAME)
        var frameIndex = 0

        BufferedOutputStream(FileOutputStream(file), 64 * 1024).use { output ->
            writeAscii(output, "RIFF")
            writeIntLe(output, 36 + dataBytes)
            writeAscii(output, "WAVE")
            writeAscii(output, "fmt ")
            writeIntLe(output, 16) // PCM fmt chunk size
            writeShortLe(output, 1) // linear PCM
            writeShortLe(output, CHANNELS)
            writeIntLe(output, SAMPLE_RATE)
            writeIntLe(output, SAMPLE_RATE * BYTES_PER_FRAME)
            writeShortLe(output, BYTES_PER_FRAME)
            writeShortLe(output, BITS_PER_SAMPLE)
            writeAscii(output, "data")
            writeIntLe(output, dataBytes)

            while (frameIndex < frames) {
                val count = min(BLOCK_FRAMES, frames - frameIndex)
                var byteIndex = 0
                repeat(count) {
                    val t = frameIndex.toDouble() / SAMPLE_RATE
                    val value = synthesizeSample(id, kind, t, durationSeconds, noise)
                    val pcm = (value.coerceIn(-0.96, 0.96) * 32_767.0).toInt()
                    buffer[byteIndex++] = (pcm and 0xFF).toByte()
                    buffer[byteIndex++] = ((pcm ushr 8) and 0xFF).toByte()
                    frameIndex++
                }
                output.write(buffer, 0, byteIndex)
            }
        }
    }

    private fun synthesizeSample(
        id: String,
        kind: Kind,
        t: Double,
        duration: Int,
        noise: NoiseState,
    ): Double {
        val white = noise.nextWhite()
        val pink = noise.nextPink(white)
        val brown = noise.nextBrown(white)

        val raw = when (kind) {
            Kind.NATURE -> natureSample(id, t, white, pink, brown, noise)
            Kind.DAILY -> dailySample(id, t, white, pink, brown, noise)
            Kind.MELODY -> melodySample(id, t)
            Kind.ALARM -> alarmSample(id, t, white, pink)
        }

        // 파일 시작/끝에서 클릭이 나지 않도록 짧은 코사인 페이드 적용. 수면음은 0.45초.
        val fadeSeconds = if (kind == Kind.MELODY) 1.2 else 0.45
        val fadeIn = (t / fadeSeconds).coerceIn(0.0, 1.0)
        val fadeOut = ((duration - t) / fadeSeconds).coerceIn(0.0, 1.0)
        val edge = min(fadeIn, fadeOut)
        val smoothEdge = 0.5 - 0.5 * kotlin.math.cos(PI * edge)
        return raw * smoothEdge
    }

    private fun natureSample(
        id: String,
        t: Double,
        white: Double,
        pink: Double,
        brown: Double,
        noise: NoiseState,
    ): Double {
        val slowGust = 0.55 + 0.45 * sin(2.0 * PI * 0.055 * t + 0.7)
        val wave = 0.22 + 0.78 * (0.5 + 0.5 * sin(2.0 * PI * 0.075 * t - 1.0)).pow(2.0)
        return when (id) {
            "flowing_brook_stream" -> 0.105 * pink + 0.025 * white + 0.012 * sin(2.0 * PI * (92.0 + 5.0 * sin(t * 0.31)) * t)
            "winter_night_wind" -> 0.15 * brown * slowGust + 0.018 * pink
            "crackling_campfire" -> 0.045 * pink + 0.012 * brown + crackle(noise, 0.000045f, 0.38)
            "tent_rain_camping" -> 0.105 * pink + 0.025 * white + crackle(noise, 0.00007f, 0.22)
            "rolling_ocean_waves" -> 0.13 * brown * wave + 0.022 * pink
            "bamboo_forest_drizzle" -> 0.075 * pink + 0.055 * brown * slowGust + 0.018 * white
            "dawn_lake_water" -> 0.055 * pink + 0.018 * brown + birdChirp(t, 7.2, 0.22, 1_850.0, 2_650.0, 0.025)
            "tropical_rainforest_night" -> 0.052 * pink + cricketChirp(t, 2.4, 0.13, 4_200.0, 5_100.0, 0.035)
            "window_rain" -> 0.095 * pink + 0.022 * white + crackle(noise, 0.00009f, 0.20)
            "desert_sand_wind" -> 0.14 * brown * slowGust + 0.028 * pink
            "dry_reed_rustle" -> 0.060 * white * (0.35 + 0.65 * slowGust) + 0.035 * pink
            "summer_night_cricket" -> 0.018 * pink + cricketChirp(t, 1.15, 0.18, 4_700.0, 5_600.0, 0.055)
            else -> 0.06 * pink
        }
    }

    private fun dailySample(
        id: String,
        t: Double,
        white: Double,
        pink: Double,
        brown: Double,
        noise: NoiseState,
    ): Double {
        val hum = { hz: Double, amp: Double -> amp * sin(2.0 * PI * hz * t) }
        val softPulse = 0.5 + 0.5 * sin(2.0 * PI * 0.62 * t)
        return when (id) {
            "sleeper_train_cabin" -> 0.045 * pink + 0.025 * brown + hum(48.0, 0.018) + hum(96.0, 0.008)
            "air_purifier" -> 0.055 * pink + 0.012 * white + hum(118.0, 0.009)
            "cat_purring_soft" -> 0.035 * brown + 0.018 * pink + hum(28.0, 0.009 * (0.4 + 0.6 * softPulse))
            "snow_footsteps" -> 0.012 * pink + if (t % 1.35 < 0.22) 0.075 * white * sin(PI * (t % 1.35) / 0.22) else 0.0
            "dawn_airplane_cabin" -> 0.035 * pink + hum(55.0, 0.014) + hum(110.0, 0.008) + hum(165.0, 0.003)
            "deep_sea_hull_hum" -> 0.025 * pink + hum(42.0, 0.020) + hum(84.0, 0.010) + hum(126.0, 0.004)
            "quiet_library_room" -> 0.022 * pink + hum(60.0, 0.004) + if (t % 4.8 < 0.012) 0.018 * white else 0.0
            "distant_harbor_horn" -> 0.018 * pink + lowHorn(t)
            "soft_electric_fan" -> 0.025 * pink + hum(60.0, 0.016) + hum(120.0, 0.007) + hum(180.0, 0.002)
            "pen_writing_paper" -> 0.018 * pink + 0.042 * white * (0.12 + 0.88 * (0.5 + 0.5 * sin(2.0 * PI * 0.72 * t)).pow(3.0))
            "blanket_rustling" -> 0.018 * pink + 0.055 * white * (0.15 + 0.85 * (0.5 + 0.5 * sin(2.0 * PI * 0.19 * t + 1.2)).pow(4.0)) + crackle(noise, 0.000025f, 0.15)
            else -> 0.03 * pink
        }
    }

    /** 별도 곡을 복제하지 않는 새 4화음 진행과 5음계 기반의 느린 플럭/패드 합성. */
    private fun melodySample(id: String, t: Double): Double {
        val hash = id.hashCode().ushr(1)
        val bpm = 54.0 + (hash % 9)
        val beat = 60.0 / bpm
        val stepDuration = beat * 1.5
        val step = (t / stepDuration).toInt()
        val local = t - step * stepDuration
        val progression = intArrayOf(0, 5, 3, 4)
        val chord = progression[(t / (beat * 8.0)).toInt() % progression.size]
        val scale = intArrayOf(0, 2, 4, 7, 9, 12, 9, 7, 4, 2, 0, 4, 7, 9, 12, 14)
        val motifShift = hash % 3
        val degree = scale[(step + motifShift) % scale.size]
        val baseMidi = 52 + (hash % 4)
        val noteHz = midiToHz(baseMidi + chord + degree)
        val noteEnvelope = when {
            local < 0.10 -> local / 0.10
            else -> exp(-(local - 0.10) * 1.65)
        }
        val pluckPhase = 2.0 * PI * noteHz * local
        val pluck = sin(pluckPhase) + 0.24 * sin(pluckPhase * 2.0) + 0.08 * sin(pluckPhase * 3.0)

        val root = midiToHz(baseMidi - 12 + chord)
        val third = midiToHz(baseMidi - 12 + chord + 4)
        val fifth = midiToHz(baseMidi - 12 + chord + 7)
        val pad = 0.020 * sin(2.0 * PI * root * t) +
            0.013 * sin(2.0 * PI * third * t + 0.2) +
            0.011 * sin(2.0 * PI * fifth * t + 0.5)

        // 하프/벨 계열은 고조파를 조금 더하고, 피아노/패드는 기본 파형을 부드럽게 유지한다.
        val brighter = id.contains("harp") || id.contains("bach") || id.contains("swan")
        val timbre = if (brighter) pluck else (0.82 * pluck + 0.18 * sin(pluckPhase * 2.0))
        return 0.070 * timbre * noteEnvelope + pad
    }

    private fun alarmSample(id: String, t: Double, white: Double, pink: Double): Double {
        return when (id) {
            "bird" -> 0.018 * pink + birdChirp(t, 1.05, 0.24, 1_700.0, 2_900.0, 0.20) +
                birdChirp(t + 0.28, 1.05, 0.16, 2_200.0, 3_200.0, 0.12)
            "cricket" -> 0.012 * pink + cricketChirp(t, 0.78, 0.24, 3_800.0, 5_200.0, 0.17)
            "piano" -> 0.015 * pink + alarmPiano(t)
            "wave" -> 0.065 * pink * (0.25 + 0.75 * (0.5 + 0.5 * sin(2.0 * PI * 0.12 * t))) +
                0.055 * sin(2.0 * PI * 659.25 * t) * (0.3 + 0.7 * (0.5 + 0.5 * sin(2.0 * PI * 0.08 * t)))
            "upbeat" -> 0.008 * pink + alarmUpbeat(t)
            else -> 0.025 * white
        }
    }

    private fun alarmPiano(t: Double): Double {
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 659.25, 587.33, 698.46, 880.0, 698.46)
        val stepDuration = 0.42
        val local = t % stepDuration
        val frequency = notes[(t / stepDuration).toInt() % notes.size]
        val envelope = exp(-local * 4.3) * min(1.0, local / 0.015)
        val phase = 2.0 * PI * frequency * local
        return 0.19 * envelope * (sin(phase) + 0.20 * sin(phase * 2.0) + 0.06 * sin(phase * 3.0))
    }

    private fun alarmUpbeat(t: Double): Double {
        val notes = doubleArrayOf(659.25, 783.99, 987.77, 783.99, 698.46, 880.0, 1_046.5, 880.0)
        val stepDuration = 0.30
        val local = t % stepDuration
        val frequency = notes[(t / stepDuration).toInt() % notes.size]
        val envelope = exp(-local * 5.0) * min(1.0, local / 0.012)
        return 0.15 * envelope * sin(2.0 * PI * frequency * local)
    }

    private fun birdChirp(t: Double, period: Double, length: Double, startHz: Double, endHz: Double, amplitude: Double): Double {
        val cycle = t % period
        if (cycle >= length) return 0.0
        val x = cycle / length
        val phase = 2.0 * PI * (startHz * cycle + (endHz - startHz) * cycle * cycle / (2.0 * length))
        return amplitude * sin(phase) * sin(PI * x) * (0.75 + 0.25 * sin(2.0 * PI * 7.0 * cycle))
    }

    private fun cricketChirp(t: Double, period: Double, length: Double, startHz: Double, endHz: Double, amplitude: Double): Double {
        val cycle = t % period
        if (cycle >= length) return 0.0
        val x = cycle / length
        val phase = 2.0 * PI * (startHz * cycle + (endHz - startHz) * cycle * cycle / (2.0 * length))
        val pulse = if ((cycle * 34.0) % 1.0 < 0.58) 1.0 else 0.18
        return amplitude * sin(phase) * sin(PI * x) * pulse
    }

    private fun lowHorn(t: Double): Double {
        val cycle = t % 11.0
        if (cycle > 2.2) return 0.0
        val envelope = sin(PI * (cycle / 2.2)).pow(1.4)
        return 0.075 * envelope * (sin(2.0 * PI * 174.61 * cycle) + 0.42 * sin(2.0 * PI * 261.63 * cycle))
    }

    private fun crackle(noise: NoiseState, probability: Float, amplitude: Double): Double {
        if (!noise.nextChance(probability)) return 0.0
        return noise.nextWhite() * amplitude
    }

    private fun midiToHz(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    private class NoiseState(seed: Long) {
        private val random = Random(seed)
        private var b0 = 0.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var b3 = 0.0
        private var b4 = 0.0
        private var b5 = 0.0
        private var b6 = 0.0
        private var brown = 0.0

        fun nextWhite(): Double = random.nextDouble() * 2.0 - 1.0

        fun nextPink(white: Double): Double {
            b0 = 0.99886 * b0 + white * 0.0555179
            b1 = 0.99332 * b1 + white * 0.0750759
            b2 = 0.96900 * b2 + white * 0.1538520
            b3 = 0.86650 * b3 + white * 0.3104856
            b4 = 0.55000 * b4 + white * 0.5329522
            b5 = -0.7616 * b5 - white * 0.0168980
            val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362
            b6 = white * 0.115926
            return pink * 0.11
        }

        fun nextBrown(white: Double): Double {
            brown = (brown + white * 0.018).coerceIn(-1.0, 1.0) * 0.9995
            return brown
        }

        fun nextChance(probability: Float): Boolean = random.nextFloat() < probability
    }

    private fun writeAscii(output: BufferedOutputStream, text: String) {
        output.write(text.toByteArray(Charsets.US_ASCII))
    }

    private fun writeIntLe(output: BufferedOutputStream, value: Int) {
        output.write(value and 0xFF)
        output.write((value ushr 8) and 0xFF)
        output.write((value ushr 16) and 0xFF)
        output.write((value ushr 24) and 0xFF)
    }

    private fun writeShortLe(output: BufferedOutputStream, value: Int) {
        output.write(value and 0xFF)
        output.write((value ushr 8) and 0xFF)
    }
}
