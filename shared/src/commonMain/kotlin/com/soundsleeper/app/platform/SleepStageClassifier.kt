package com.soundsleeper.app.platform

/**
 * 온디바이스 수면 단계 분류기 — `sleep_model.tflite` (입력 계약 7: 피처 336 = 252 + BCG 심박 6열×7, REM/Light 판별기 그래프 내장).
 *
 * 💡 2026-11-26: 배포 모델이 **밤 단위 피처 GBDT** 로 바뀌었다(이전: 가속도 파형 3입력 딥모델).
 *   입력  features (1, [N_FEATURES]=336) — [com.soundsleeper.app.util.SleepFeatureModel.nightFeatures] 의 한 행
 *   출력  probs    (1, 4)                — Wake / Light / Deep / REM 확률
 * 트리 앙상블(300회 × 4클래스, 깊이 23)을 gather/where 고정 반복으로 편 그래프라 TFLite 기본 연산만 쓴다.
 * 피처(밤 단위 정규화 + 앞뒤 창 평균) 계산은 Kotlin 이 하고 모델은 분류만 한다.
 *
 * 성능(bidsleep 홀드아웃 9명, 누수 없음, 심박 없음, 최종 수면도 경로):
 *   macro F1 **0.696** (Wake .671 / Light .686 / Deep .724 / REM .703), kappa 0.559 (2026-12-02, feature_model7.py).
 * 측정 중 실시간 표시는 그 시점까지의 이력만으로 피처를 만들어(미래 문맥 없음) 이보다 낮다.
 */
expect class SleepStageClassifier {
    companion object {
        /** 입력 피처 폭. `ml/script/feature_model.py` 의 `N_FM_FEATURES` 와 같아야 한다. */
        val N_FEATURES: Int
    }

    /**
     * 피처 행들(각 [N_FEATURES] 열)을 받아 행마다 클래스 확률(길이 [AccelChannels.NUM_CLASSES])을 돌려준다.
     * 밤 전체를 한 번에 넣어도 되고(최종 수면도), 마지막 한 행만 넣어도 된다(실시간).
     */
    fun classifyFeatures(features: List<DoubleArray>): List<FloatArray>

    /** 인터프리터와 네이티브 자원을 해제한다. */
    fun close()

    /** 추론 가능한 상태인지. 모델이 없는 플랫폼은 항상 false 를 돌려준다. */
    fun isReady(): Boolean
}
