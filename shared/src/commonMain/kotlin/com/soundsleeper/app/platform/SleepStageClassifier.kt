package com.soundsleeper.app.platform

/**
 * 온디바이스 수면 단계 분류기.
 *
 * 💡 채널 인덱스/채널 수/클래스 수 같은 **입력 레이아웃 상수는 [AccelChannels]로 옮겼습니다.**
 * 이전에는 이 expect/actual 안에 있어서 androidMain / jvmMain 양쪽에 똑같이 복제돼 있었고,
 * 복제된 값은 조용히 어긋납니다(실제로 androidMain이 NUM_CLASSES=5를 선언한 채 4클래스 모델을
 * 돌린 적이 있습니다). 플랫폼마다 다른 것은 모델 파일과 정규화 상수뿐입니다.
 *
 * 💡 **모델 입력이 2개로 바뀌었습니다.**
 *   raw_input    (1, CONTEXT_LEN, 1500, 4)  — 가속도 파형 x/y/z + tilt
 *   scalar_input (1, CONTEXT_LEN, 18)       — 에포크 스칼라 특징([AccelChannels.NUM_SCALARS])
 * 이전 7채널 단일 입력은 상수 3개를 1500번 복제해 넣고 있었습니다(입력의 43%가 중복).
 *
 * ⚠️ **스칼라 18개 중 마지막 6개는 심박 파생 열입니다**
 * (hr_dbpm / hr_var5 / hr_rel / hr_var15 / hr_rmssd / hr_available).
 * 폰 자체에는 심박 센서가 없으므로 두 경로가 **둘 다 정상**입니다:
 *
 *  · 워치 있음 — [HeartRateSource]가 Health Connect 로 bpm 을 읽어 채웁니다.
 *  · 워치 없음 — 여섯 열 전부 0 + 플래그 0. 모델도 그 조건을 함께 학습합니다
 *    (`train.py --hr-dropout` 기본 **0.5** — 창 단위로 절반은 보고 절반은 못 봅니다).
 *
 * 성능 수치를 읽을 때 주의할 것: 심박이 있는 손목 데이터로 재면 macro F1 0.5201 이지만
 * **심박을 끈 조건에서는 0.4184** 입니다. 두 수치를 섞지 말고 항상 나란히 보고합니다
 * (`postprocess.py evaluate --no-hr` / 생략).
 */
expect class SleepStageClassifier {
    companion object {

        /**
         * 온디바이스 모델이 한 번에 필요로 하는 시퀀스 길이(epoch 개수).
         * SleepAnalyzer는 이 길이만큼 epoch를 모아서 호출해야 합니다.
         * **`ml/script/train.py` 의 CONTEXT_LEN 과 같아야 합니다.**
         */
        val CONTEXT_LEN: Int

        /**
         * raw_input 정규화 상수 (길이 = [AccelChannels.NUM_CHANNELS]).
         * `ml/script/convert.py` 가 학습 통계에서 계산해 붙여넣을 리터럴을 출력하고,
         * `preprocess.py stats` 가 이 파일을 읽어 불일치를 잡아냅니다 — 손으로 유지하는
         * 값의 드리프트를 막기 위함입니다.
         */
        val RAW_CHANNEL_MEAN: FloatArray
        val RAW_CHANNEL_STD: FloatArray

        /** scalar_input 정규화 상수 (길이 = [AccelChannels.NUM_SCALARS]). */
        val SCALAR_MEAN: FloatArray
        val SCALAR_STD: FloatArray
    }

    /**
     * 최근 CONTEXT_LEN개 epoch를 받아 가장 최근 epoch의 수면 단계 클래스 인덱스를 추론한다.
     *
     * @param rawData    CONTEXT_LEN × WINDOW_SIZE × NUM_CHANNELS — 가속도 파형
     * @param scalarData CONTEXT_LEN × NUM_SCALARS — 에포크 스칼라 특징
     */
    fun classifySleepStage(
        rawData: List<List<FloatArray>>,
        scalarData: List<FloatArray>,
    ): Int

    /**
     * [classifySleepStage]와 같은 추론을 하되 argmax 대신 **가장 최근 epoch 의 클래스 확률
     * 분포 전체**를 돌려준다(길이 = [AccelChannels.NUM_CLASSES]).
     *
     * 왜 필요한가: 기기에서 Viterbi 디코딩([SleepHypnogramDecoder])을 하려면 epoch 마다의
     * 확률이 필요하다. argmax 로 납작하게 만들면 전이확률과 비교할 근거가 사라진다.
     */
    fun classifyProbabilities(
        rawData: List<List<FloatArray>>,
        scalarData: List<FloatArray>,
    ): FloatArray

    /** 인터프리터와 네이티브 자원을 해제한다. */
    fun close()

    /** 추론 가능한 상태인지. 모델이 없는 플랫폼은 항상 false 를 돌려준다. */
    fun isReady(): Boolean
}
