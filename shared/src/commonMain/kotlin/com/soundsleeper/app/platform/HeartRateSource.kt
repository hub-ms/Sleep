package com.soundsleeper.app.platform

/**
 * 한 epoch(30초) 구간에서 읽어 온 심박 표본.
 *
 * 왜 "표본 묶음"으로 돌려주나: 에포크당 bpm 하나만 받으면 변동성 특징을 만들 수 없다.
 * 모델이 쓰는 심박 특징은 대부분 **변동성**(`hr_var5` · `hr_var15` · `hr_rmssd`)이고,
 * 그 중 실측 기여가 가장 큰 것도 변동성 쪽이다(bidsleep 복구 심박 실측:
 * `hr_var15` Deep AUC 0.743 / `hr_rmssd` Deep 0.751 vs `hr_dbpm` 0.660).
 */
data class HeartRateSamples(
    /** 구간 안의 bpm 표본. **시간 오름차순**. 비어 있으면 그 epoch 는 심박 없음이다. */
    val bpm: FloatArray,
    /**
     * 워치가 RMSSD(ms)를 **직접** 주면 그 값, 없으면 null.
     *
     * Health Connect 의 `HeartRateVariabilityRmssdRecord` 를 지원하는 기기(갤럭시 워치 등)는
     * 실측 RMSSD 를 준다. 발표 수치에서 0.75 를 넘긴 사례가 전부 RR 간격급 심박을 쓴다.
     *
     * ⚠️ **지금은 읽어 두기만 하고 모델에 넣지 않는다.** 학습 데이타(bidsleep·sleep_accel)
     * 에는 에포크당 bpm 중앙값 하나뿐이라 실측 RMSSD 가 없다. 추론에서만 넣으면 학습 때
     * 본 적 없는 입력이 되고, 그게 이 저장소가 두 번 당한 실패다(심박 착시 0.5201↔0.4184).
     * 모델의 `hr_rmssd` 열은 bpm 차분으로 만든 대리값이고, 양쪽이 **같은 식**이다.
     * MESA 의 RR 간격을 쓰는 단계에서 이 값이 실제로 입력에 들어간다.
     */
    val rmssdMs: Float?,
) {
    // data class 가 FloatArray 를 참조 비교하므로 직접 구현한다(테스트에서 값 비교가 필요하다).
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HeartRateSamples) return false
        return rmssdMs == other.rmssdMs && bpm.contentEquals(other.bpm)
    }

    override fun hashCode(): Int = bpm.contentHashCode() * 31 + rmssdMs.hashCode()
}

/**
 * 심박 공급원. 지금은 **스마트워치(Health Connect)** 가 유일한 실제 구현이다.
 *
 * ⚠️ 폰에는 심박 센서가 없다. 이 인터페이스가 없거나 [isAvailable] 이 false 면 모델은
 * `hr_available = 0` 으로 돌고, 그건 **정상 동작 경로**다 — 실측된 심박 없는 성능
 * (macro F1 0.4184)으로 우아하게 열화한다. 심박이 있으면 0.52 이상으로 올라간다.
 *
 * 구현을 붙이는 곳: `AndroidModule.kt` 의 Koin `single<HeartRateSource> { ... }`.
 * jvm(데스크톱·테스트)에는 구현이 없고, 그래서 [com.soundsleeper.app.util.SleepAnalyzer]
 * 가 이 의존성을 **nullable** 로 받는다.
 */
interface HeartRateSource {

    /**
     * 심박을 실제로 읽을 수 있는가 — 권한이 있고, 데이타를 주는 기기가 연결돼 있는가.
     *
     * 권한만 보고 판단하면 안 된다: 권한이 있어도 워치를 안 찬 밤에는 데이타가 0건이다.
     * 그래서 구현은 **최근 구간을 실제로 조회해** 표본이 들어오는지 확인한다.
     */
    suspend fun isAvailable(): Boolean

    /**
     * `[startEpochMillis, endEpochMillis)` 구간의 심박을 읽는다.
     *
     * 표본이 하나도 없으면 null 을 돌려준다 — 호출부는 그걸 "이 epoch 는 심박 없음"으로
     * 다루고 `hr_available = 0` 을 보낸다. **0 bpm 같은 가짜 값을 채워 넣으면 안 된다**:
     * 모델은 결측을 값이 아니라 플래그로 보도록 학습돼 있다.
     */
    suspend fun read(startEpochMillis: Long, endEpochMillis: Long): HeartRateSamples?
}
