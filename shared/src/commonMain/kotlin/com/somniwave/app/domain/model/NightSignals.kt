package com.somniwave.app.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * 측정 중 1분마다 남기는 보조 신호(움직임·밝기). 깬 원인 분석([com.somniwave.app.domain.insight.WakeCauseAnalyzer])이
 * "깨기 직전에 뒤척였는지·불이 켜졌는지"를 판정하는 데 쓴다.
 *
 * 로컬 전용이다(서버 백업에는 없다). 재설치 후 복원한 세션은 이 값이 없어 소음·미상만 판정한다.
 *
 * - [t]: 그 1분 구간이 끝난 시각(epoch ms)
 * - [activity]: 가속도 활동량 평균(g). 측정 불가면 null
 * - [lux]: 주변 밝기 평균. 센서가 없으면 null
 * - [breathRate]: 호흡수(분당 회) 평균. 품질 게이트를 넘은 에포크만 모은다. 없으면 null(예전 기록 포함)
 */
@Serializable
data class SignalSample(
    val t: Long,
    val activity: Float? = null,
    val lux: Float? = null,
    val breathRate: Float? = null,
)

/**
 * 스마트 알람이 실제로 어떻게 울렸는지. 리포트의 "몇 분 일찍 깨웠어요" 카드가 쓴다. 로컬 전용.
 *
 * - [firedAtMillis]/[targetMillis]: 실제로 울린 시각과 사용자가 정한 기상 시각
 * - [stage]: 울린 순간의 수면 단계 이름(AWAKE/N1/N2). 정시에 울렸으면 null
 * - [reasons]: 근거 신호 코드([REASON_MOVEMENT] 등). 단계만으로 판정했으면 비어 있다
 * - [fallback]: 창 안에서 얕은 잠을 못 찾아 설정한 시각에 울렸다
 */
@Serializable
data class SmartWakeResult(
    val firedAtMillis: Long,
    val targetMillis: Long,
    val stage: String? = null,
    val reasons: List<String> = emptyList(),
    val fallback: Boolean = false,
) {
    /** 설정 시각보다 몇 분 일찍 울렸는지(0 이상). */
    val minutesEarly: Int get() = ((targetMillis - firedAtMillis) / 60_000.0).roundToInt().coerceAtLeast(0)

    companion object {
        const val REASON_MOVEMENT = "movement"
        const val REASON_HEART = "heart"
        const val REASON_BREATH = "breath"
        const val REASON_LIGHT = "light"
    }
}

/**
 * 30초 에포크 신호를 1분 평균으로 모은다. 측정 매니저가 에포크마다 [add]를 부르고, 종료 때 [snapshot]을 세션에 넣는다.
 * 하룻밤(8시간) 480행 남짓, JSON 수 KB라 DB에 그대로 둔다.
 */
class NightSignalRecorder(private val bucketMillis: Long = 60_000L) {
    private val samples = ArrayList<SignalSample>()
    private var bucketEnd = -1L
    private val activities = ArrayList<Float>()
    private val luxes = ArrayList<Float>()
    private val breathRates = ArrayList<Float>()

    fun add(timestampMillis: Long, activity: Float?, lux: Float?, breathRate: Float? = null) {
        if (bucketEnd < 0) bucketEnd = timestampMillis + bucketMillis
        while (timestampMillis >= bucketEnd) {
            flush()
            bucketEnd += bucketMillis
        }
        activity?.let { activities += it }
        lux?.let { luxes += it }
        breathRate?.let { breathRates += it }
    }

    private fun flush() {
        if (activities.isEmpty() && luxes.isEmpty() && breathRates.isEmpty()) return
        samples += SignalSample(
            t = bucketEnd,
            activity = activities.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            lux = luxes.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            breathRate = breathRates.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
        )
        activities.clear()
        luxes.clear()
        breathRates.clear()
    }

    /** 지금까지 모은 1분 샘플(진행 중인 구간 포함). */
    fun snapshot(): List<SignalSample> {
        flush()
        return samples.toList()
    }

    fun clear() {
        samples.clear(); activities.clear(); luxes.clear(); breathRates.clear(); bucketEnd = -1L
    }
}
