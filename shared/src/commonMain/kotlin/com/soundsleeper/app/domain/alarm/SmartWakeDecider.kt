package com.soundsleeper.app.domain.alarm

import com.soundsleeper.app.enum_.PredictionStageType

/** 스마트 알람이 깨워도 되는 "얕은" 단계. 깨어 있는 중(AWAKE)이면 바로 울려도 불편이 없다. */
private val LIGHT_STAGES = setOf(PredictionStageType.AWAKE, PredictionStageType.N1, PredictionStageType.N2)

/**
 * 스마트 알람 판정(순수 함수). 측정 중 에포크(30초)마다 새 수면 단계가 나올 때 호출한다.
 *
 * 기상 시각 [endMillis] 의 [rangeMinutes] 분 전부터 기상 시각 직전까지의 창 안에서
 * 처음으로 얕은 단계(AWAKE/N1/N2)가 나오면 true — 그때 알람을 일찍 울린다.
 * 깊은 잠(N3)·REM 에서는 깨우지 않고, 끝내 얕은 단계가 안 나오면 정시 알람이 그대로 울린다.
 *
 * 이른 기상을 하지 않는 경우:
 * - 기능이 꺼져 있거나 범위가 0 이하
 * - mock 모드(모델 없이 무작위 단계를 내는 내부 테스트 빌드) — 무작위 단계로 깨우면 안 된다
 * - 측정을 창이 열린 뒤에 시작함([startMillis] > 창 시작) — 잠들기도 전에 울리는 걸 막는다
 */
fun decideSmartWake(
    nowMillis: Long,
    startMillis: Long,
    endMillis: Long,
    enabled: Boolean,
    rangeMinutes: Int,
    stage: PredictionStageType?,
    isMock: Boolean,
): Boolean {
    if (!enabled || isMock || rangeMinutes <= 0 || stage == null) return false
    val windowStart = endMillis - rangeMinutes * 60_000L
    if (startMillis > windowStart) return false
    if (nowMillis < windowStart || nowMillis >= endMillis) return false
    return stage in LIGHT_STAGES
}
