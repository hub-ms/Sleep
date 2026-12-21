package com.somniwave.app.domain.alarm

import com.somniwave.app.enum_.PredictionStageType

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
 * - 실제 측정 시작 시각 이전에는 판정하지 않는다. 측정을 알람 범위 안에서 시작한 경우에는
 *   측정 시작 시각부터 범위를 적용해 스마트 알람이 통째로 비활성화되지 않게 한다.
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
    val configuredWindowStart = endMillis - rangeMinutes * 60_000L
    // 실제 측정 시작보다 앞선 구간은 수면 단계가 없으므로 판정하지 않는다.
    // 다만 측정을 설정 범위가 시작된 뒤에 시작했다고 해서 스마트 알람 전체를 막지는 않는다.
    val effectiveWindowStart = maxOf(startMillis, configuredWindowStart)
    if (nowMillis < effectiveWindowStart || nowMillis >= endMillis) return false
    return stage in LIGHT_STAGES
}
