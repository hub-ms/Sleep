package com.soundsleeper.app.platform

import android.content.Context
import android.content.res.AssetManager
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

actual class SleepStageClassifier {
    actual companion object {
        /**
         * `ml/script/train.py` 의 CONTEXT_LEN 과 같아야 한다.
         *
         * 🐛 이 값이 60 으로 박혀 있었는데 학습은 20 이었다. 모델 입력 shape 이
         * (1, 20, 1500, 4) 인데 앱이 60 epoch 분량을 채워 보내면 버퍼 크기가 3배가 되어
         * 추론이 실패한다. 학습 쪽 값으로 맞춘다.
         */
        actual const val CONTEXT_LEN = 20

        // ── 정규화 상수 ────────────────────────────────────────────────────────
        // 생성: `python ml/script/preprocess.py stats --domain accel`
        //   → ml/data/accel_domain/norm_stats.npy 저장 + 불일치 시 교체용 리터럴 출력
        //     (preprocess.check_kotlin_parity 가 이 파일을 직접 읽어 비교한다).
        // 학습과 앱이 **같은 .npy 를 기준**으로 정규화해야 하므로, 데이터셋이나 채널 정의를
        // 바꾸면 위 명령을 다시 돌려 아래 네 줄을 반드시 갱신할 것.
        // 2026-11-12 갱신: 20261112_052210_hr15_fold2of5 체크포인트 변환 시 출력된 값으로
        // 교체(ml/script/convert.py). 이전 값은 2026-11-02 deploy_fold0of1 체크포인트
        // 것이었는데, 그 체크포인트는 scalar_input이 15열(구 아키텍처)이라 지금
        // AccelChannels.NUM_SCALARS=19와 어긋나 있었다 — 기기에서 모델 초기화가
        // 실패(또는 mock 폴백)했을 수 있는 상태였다. 이번 교체로 그 불일치도 같이 고쳐진다.
        actual val RAW_CHANNEL_MEAN = floatArrayOf(0.016399f, -0.010002f, 0.594414f, 0.038298f)
        actual val RAW_CHANNEL_STD = floatArrayOf(0.408657f, 0.400558f, 0.562528f, 0.179897f)
        // 마지막 7개는 심박 파생 6열 + 호흡 주기성 1열이다
        // (hr_dbpm / hr_var5 / hr_rel / hr_var15 / hr_rmssd / hr_available / breath_regularity).
        //  · 값 5개의 평균/표준편차는 **심박이 있는 에포크만으로** 냈다. 결측을 0 으로
        //    채운 채 전체 평균을 내면 심박 없는 데이타가 섞여 평균이 0 쪽으로 끌린다.
        //    실측 기준: 193,594 에포크 중 심박 있는 187,196개(96.7%)로만 계산.
        //  · hr_available 은 정규화하지 않는다 → mean 0 / std 1. 0 과 1 이 그대로 들어가야
        //    "심박 없음"이 모델에 신호로 보인다.
        //  · hr_rel 은 비율이라 평균이 1 근처(1.0067)이고 표준편차가 작다(0.1092).
        //  · breath_regularity 는 학습 시 0 상태로 학습되므로 mean 0 / std 1 로 둔다.
        //    앱에서 초음파 호흡 측정이 활성화되면 이 값이 채워진다.
        // ⚠️ 주석은 리터럴 **밖**에 둔다. preprocess.check_kotlin_parity 가 이 선언을
        //    정규식으로 읽어 대조하므로 괄호가 든 주석이 안에 있으면 파싱이 끊긴다.
        actual val SCALAR_MEAN = floatArrayOf(
            0.000713f, 0.000010f, 0.000873f, 0.000009f, 0.692425f, 0.474841f,
            0.047746f, 0.009725f, -0.124608f, -0.096350f, -0.391376f, 0.037665f,
            2.170274f, 1.952551f, 1.011444f, 2.764014f, 3.162344f, 0.000000f,
            0.000000f,
        )
        actual val SCALAR_STD = floatArrayOf(
            0.002215f, 0.000658f, 0.002766f, 0.000503f, 0.003325f, 0.283326f,
            0.712852f, 0.699619f, 0.344690f, 0.461071f, 0.688003f, 0.151571f,
            3.778896f, 2.436272f, 0.104332f, 2.672614f, 3.045215f, 1.000000f,
            1.000000f,
        )

        /**
         * 모델 파일 경로. Compose Multiplatform 의 `composeResources/files/` 는 Android 빌드에서
         * **assets 아래 이 경로로 패키징**된다(AndroidMusicPlayer 가 .ogg 를 같은 방식으로 읽는다).
         * 그래서 `Res.readBytes`(suspend + ByteArray 복사) 대신 AssetManager 로 **메모리 매핑**해
         * TFLite 에 바로 넘길 수 있다 — 복사가 없고 initialize() 를 suspend 로 만들 필요도 없다.
         */
        private const val MODEL_ASSET_PATH =
            "composeResources/com.soundsleeper.app.resources/files/sleep_model.tflite"

        // ── mock 모드 상수 (실제 모델이 없을 때만 쓰임, mockModeEnabled 참고) ──────────────
        // SleepAnalyzer.indexToStage 의 매핑과 같아야 한다: 0=AWAKE, 1=LIGHT, 2=DEEP, 3=REM.
        private const val CLASS_AWAKE = 0
        private const val CLASS_LIGHT = 1
        private const val CLASS_DEEP = 2
        private const val CLASS_REM = 3

        /** 가짜 수면그래프의 시간 압축 배율. 18이면 실제 5분이 가상 90분(주기 1회)이 된다. */
        private const val MOCK_TIME_SCALE = 18.0

        /** 가상 수면주기 길이(분) — 실제 사람의 NREM/REM 주기와 같은 90분. */
        private const val MOCK_CYCLE_MIN = 90.0

        /** 가상 입면 잠복기(분). MOCK_TIME_SCALE=18에서 실제 약 33초에 해당한다. */
        private const val MOCK_SLEEP_LATENCY_MIN = 10.0

        private const val TAG = "SleepStageClassifier"
    }

    private var interpreter: Interpreter? = null
    private var isInitialized = false

    /**
     * 실제 TFLite 모델 없이 가짜 수면단계를 돌려주는 모드([isMockMode]로 조회).
     * [initialize]에 allowMock=true로 들어왔고 모델 로드가 실패했을 때만 켜진다.
     *
     * ⚠️ 릴리즈 빌드는 allowMock=false(AndroidModule이 AppConfig.isDebug를 넘긴다)라
     * 가짜 리포트가 사용자에게 나가지 않는다.
     */
    private var mockModeEnabled = false

    /** [mockModeEnabled] 조회용. AndroidTrackingManager가 최소 측정시간 임계값을 낮출 때 참조한다. */
    fun isMockMode() = mockModeEnabled

    /** raw_input / scalar_input 의 텐서 인덱스. [initialize] 에서 shape 을 보고 정한다. */
    private var rawInputIndex = 0
    private var scalarInputIndex = 1
    private var breathInputIndex = 2

    // ========================================================================
    // 추론
    // ========================================================================

    /**
     * 최근 CONTEXT_LEN개 epoch로 추론해 가장 최근 epoch의 클래스 인덱스를 돌려준다.
     * 확률 분포를 먼저 구한 뒤 argmax 를 취한다 — 분포가 필요한 호출부는
     * [classifyProbabilities] 를 직접 쓴다.
     */
    actual fun classifySleepStage(
        rawData: List<List<FloatArray>>,
        scalarData: List<FloatArray>,
    ): Int {
        val probs = classifyProbabilities(rawData, scalarData)
        var best = 0
        for (j in probs.indices) if (probs[j] > probs[best]) best = j
        return best
    }

    /**
     * 2-입력 모델로 추론해 **가장 최근 epoch 의 클래스 확률 분포**를 돌려준다.
     *
     * 🐛 예전 구현은 입력을 shape 크기로만 분기하면서, 매칭되지 않은 입력에 **4바이트 int
     * (timeBucketId)** 를 넣었다. 지금 모델의 두 번째 입력은 `scalar_input (1,20,19)` float
     * = 1520바이트라 그 경로로 가면 추론이 그대로 실패한다. 이제 [initialize] 가 shape 을 보고
     * 두 입력의 **인덱스를 확정**해 두므로 여기서는 추측할 일이 없다.
     */
    actual fun classifyProbabilities(
        rawData: List<List<FloatArray>>,
        scalarData: List<FloatArray>,
    ): FloatArray {
        if (mockModeEnabled) return oneHot(mockStage(rawData))
        val interp = interpreter
            ?: throw IllegalStateException("모델이 초기화되지 않았습니다.")

        // 출력: (1, CONTEXT_LEN, NUM_CLASSES) softmax 확률
        val outputBuffer = ByteBuffer
            .allocateDirect(CONTEXT_LEN * AccelChannels.NUM_CLASSES * Float.SIZE_BYTES)
            .apply { order(ByteOrder.nativeOrder()) }

        val inputs = arrayOfNulls<Any>(3)
        inputs[rawInputIndex] = buildRawInputBuffer(rawData)
        inputs[scalarInputIndex] = buildScalarInputBuffer(scalarData)
        // ⚠️ 호흡 6열은 아직 **0 을 보낸다**. 초음파 복조 → 호흡 피처 계산
        // (`preprocess.build_breath_features`: 8Hz 데시메이션 → 0.1~0.6Hz 인과
        // 대역통과 → Welch 주피크·피크간격·진폭 CV)은 Kotlin 으로 이식하지 않았다.
        // 0 을 보내면 품질 열이 0 이라 모델 안의 곱셈 게이트가 호흡 임베딩을 통째로
        // 지우므로 **동작은 호흡 분기가 없던 때와 완전히 같다**(기울기도 0 이었다).
        // 이식은 BOAS 로 호흡이 실제로 Deep/REM 을 가른다고 측정된 뒤에 한다.
        inputs[breathInputIndex] = buildBreathInputBuffer()
        interp.runForMultipleInputsOutputs(inputs, mutableMapOf<Int, Any>(0 to outputBuffer))

        // 모델은 컨텍스트의 모든 epoch 에 대한 확률을 순서대로 낸다. rawData 의 마지막 원소가
        // 가장 최근(현재) epoch 이므로 그 분포만 읽는다. 시퀀스 전체의 전이 제약은 상위의
        // SleepHypnogramDecoder 가 누적 확률로 처리한다.
        outputBuffer.rewind()
        val floatBuffer = outputBuffer.asFloatBuffer()
        floatBuffer.position((CONTEXT_LEN - 1) * AccelChannels.NUM_CLASSES)
        val lastEpochProb = FloatArray(AccelChannels.NUM_CLASSES)
        floatBuffer.get(lastEpochProb)
        return lastEpochProb
    }

    private fun oneHot(index: Int): FloatArray =
        FloatArray(AccelChannels.NUM_CLASSES) { if (it == index) 1f else 0f }

    // ========================================================================
    // 입력 버퍼 조립
    // ========================================================================

    /**
     * raw_input 을 z-score 정규화해 (1 × CONTEXT_LEN × WINDOW_SIZE × NUM_CHANNELS) 로 만든다.
     * 길이 검사를 모두 require 로 막는다 — 조용히 잘못된 정규화를 하는 것보다 즉시 실패가 낫다
     * (과거에 16채널 배열의 앞 8개만 읽던 버그가 정확히 그 모양이었다).
     */
    private fun buildRawInputBuffer(rawData: List<List<FloatArray>>): ByteBuffer {
        require(rawData.size == CONTEXT_LEN) {
            "Context 길이는 $CONTEXT_LEN 이어야 합니다. (현재: ${rawData.size})"
        }
        require(
            RAW_CHANNEL_MEAN.size == AccelChannels.NUM_CHANNELS &&
                RAW_CHANNEL_STD.size == AccelChannels.NUM_CHANNELS
        ) {
            "RAW_CHANNEL_MEAN/STD 길이가 채널 수(${AccelChannels.NUM_CHANNELS})와 다릅니다 " +
                "(mean=${RAW_CHANNEL_MEAN.size}, std=${RAW_CHANNEL_STD.size}) " +
                "— python ml/script/preprocess.py stats --domain accel 로 재생성하세요."
        }

        val buf = ByteBuffer
            .allocateDirect(
                CONTEXT_LEN * AccelChannels.WINDOW_SIZE *
                    AccelChannels.NUM_CHANNELS * Float.SIZE_BYTES
            )
            .apply { order(ByteOrder.nativeOrder()) }

        for (epochIdx in 0 until CONTEXT_LEN) {
            val epoch = rawData[epochIdx]
            require(epoch.size == AccelChannels.WINDOW_SIZE) {
                "Epoch $epochIdx 의 타임스텝 수가 ${AccelChannels.WINDOW_SIZE} 과 다릅니다. (현재: ${epoch.size})"
            }
            for (timeStep in epoch) {
                require(timeStep.size == AccelChannels.NUM_CHANNELS) {
                    "채널 수가 ${AccelChannels.NUM_CHANNELS} 과 다릅니다. (현재: ${timeStep.size})"
                }
                for (ch in 0 until AccelChannels.NUM_CHANNELS) {
                    val std = RAW_CHANNEL_STD[ch]
                    buf.putFloat(if (std != 0f) (timeStep[ch] - RAW_CHANNEL_MEAN[ch]) / std else 0f)
                }
            }
        }
        buf.rewind()
        return buf
    }

    /** scalar_input 을 z-score 정규화해 (1 × CONTEXT_LEN × NUM_SCALARS) 로 만든다. */
    private fun buildScalarInputBuffer(scalarData: List<FloatArray>): ByteBuffer {
        require(scalarData.size == CONTEXT_LEN) {
            "스칼라 Context 길이는 $CONTEXT_LEN 이어야 합니다. (현재: ${scalarData.size})"
        }
        require(
            SCALAR_MEAN.size == AccelChannels.NUM_SCALARS &&
                SCALAR_STD.size == AccelChannels.NUM_SCALARS
        ) {
            "SCALAR_MEAN/STD 길이가 스칼라 수(${AccelChannels.NUM_SCALARS})와 다릅니다 " +
                "(mean=${SCALAR_MEAN.size}, std=${SCALAR_STD.size})."
        }

        val buf = ByteBuffer
            .allocateDirect(CONTEXT_LEN * AccelChannels.NUM_SCALARS * Float.SIZE_BYTES)
            .apply { order(ByteOrder.nativeOrder()) }

        for (epochIdx in 0 until CONTEXT_LEN) {
            val scalars = scalarData[epochIdx]
            require(scalars.size == AccelChannels.NUM_SCALARS) {
                "Epoch $epochIdx 의 스칼라 수가 ${AccelChannels.NUM_SCALARS} 과 다릅니다. (현재: ${scalars.size})"
            }
            for (i in 0 until AccelChannels.NUM_SCALARS) {
                val std = SCALAR_STD[i]
                buf.putFloat(if (std != 0f) (scalars[i] - SCALAR_MEAN[i]) / std else 0f)
            }
        }
        buf.rewind()
        return buf
    }

    /**
     * `breath_input (1 × CONTEXT_LEN × NUM_BREATH)` 을 만든다.
     *
     * ⚠️ 지금은 **전부 0** 이다. 호흡 6열은 정규화하지 않는다 — 스케일·오프셋 불변
     * 피처라 z-정규화를 걸면 그 불변성이 깨져 RIP(학습)↔초음파(배포) 전이가 무너진다.
     * 그래서 SCALAR_MEAN 같은 상수가 아예 없고, 값은 그대로 넣는다.
     *
     * 0 을 보내면 품질 열(BR_QUALITY)이 0 이라 모델 안의 곱셈 게이트가 호흡 임베딩을
     * 통째로 지운다 → 호흡 분기를 붙이기 전과 **출력이 완전히 같다**(ml 쪽에서
     * 기울기까지 0 임을 측정으로 확인했다). 초음파 복조에서 6열을 계산하는 Kotlin
     * 이식이 끝나면 이 함수에 그 값을 넣으면 된다.
     */
    private fun buildBreathInputBuffer(
        breathData: List<FloatArray>? = null,
    ): ByteBuffer {
        val buf = ByteBuffer
            .allocateDirect(CONTEXT_LEN * AccelChannels.NUM_BREATH * Float.SIZE_BYTES)
            .apply { order(ByteOrder.nativeOrder()) }
        if (breathData == null) {
            // allocateDirect 가 0 으로 채워 준다는 보장에 기대지 않고 명시적으로 쓴다.
            repeat(CONTEXT_LEN * AccelChannels.NUM_BREATH) { buf.putFloat(0f) }
        } else {
            require(breathData.size == CONTEXT_LEN) {
                "호흡 Context 길이는 $CONTEXT_LEN 이어야 합니다. (현재: ${breathData.size})"
            }
            for (epochIdx in 0 until CONTEXT_LEN) {
                val f = breathData[epochIdx]
                require(f.size == AccelChannels.NUM_BREATH) {
                    "Epoch $epochIdx 의 호흡 열 수가 ${AccelChannels.NUM_BREATH} 과 " +
                        "다릅니다. (현재: ${f.size})"
                }
                for (i in 0 until AccelChannels.NUM_BREATH) buf.putFloat(f[i])
            }
        }
        buf.rewind()
        return buf
    }

    // ========================================================================
    // 초기화
    // ========================================================================

    /** composeResources/files 의 .tflite 를 메모리 매핑으로 읽는다(복사 없이 바로 참조). */
    private fun loadModelFile(assetManager: AssetManager): ByteBuffer {
        val fd = assetManager.openFd(MODEL_ASSET_PATH)
        return FileInputStream(fd.fileDescriptor).channel
            .map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
    }

    /**
     * 모델을 로드하고 **두 입력의 인덱스를 shape 으로 확정**한다.
     * meta.json 의 scalar_input 폭과 [AccelChannels.NUM_SCALARS] 를 비교해 불일치 시
     * 명시적으로 실패한다 — 조용히 어긋나는 상태를 구조적으로 막는다.
     *
     * 🐛 예전에는 shape 검증이 `inputTensorCount == 1` 일 때만 돌아, 2-입력 모델에서는
     * 사실상 꺼져 있었다. 지금 모델이 바로 그 2-입력이라 검증이 전혀 작동하지 않았다.
     * 이제 두 입력 모두를 검사하고, 하나라도 기대와 다르면 초기화를 실패시킨다 —
     * 추론 시점에야 드러나는 혼란스러운 실패 대신 원인을 바로 알 수 있게 한다.
     */
    fun initialize(context: Context, allowMock: Boolean = false) {
        if (isInitialized) return
        try {
            val modelBuffer = loadModelFile(context.assets)
            interpreter = Interpreter(modelBuffer, Interpreter.Options().apply { setNumThreads(4) })
            val interp = interpreter!!
            interp.allocateTensors()

            if (interp.inputTensorCount != 3) {
                close()
                enableMockFallback(
                    allowMock,
                    "모델 입력이 ${interp.inputTensorCount}개입니다 — " +
                        "3개(raw_input, scalar_input, breath_input)여야 합니다. " +
                        "ml/script/convert.py 로 다시 변환하세요."
                )
                return
            }

            // 4차원이면 raw_input. 3차원 둘은 **마지막 차원의 폭**으로 가른다 —
            // scalar_input 은 NUM_SCALARS(19), breath_input 은 NUM_BREATH(6) 다.
            // 변환기가 어떤 순서를 쓰든 무관하게 동작하도록 이름이 아니라 shape 으로 판별한다.
            val shapes = (0 until 3).map { interp.getInputTensor(it).shape() }
            val rawIdx = shapes.indexOfFirst { it.size == 4 }
            val scalarIdx = shapes.indexOfFirst {
                it.size == 3 && it[it.size - 1] == AccelChannels.NUM_SCALARS
            }
            val breathIdx = shapes.indexOfFirst {
                it.size == 3 && it[it.size - 1] == AccelChannels.NUM_BREATH
            }
            if (rawIdx < 0 || scalarIdx < 0 || breathIdx < 0 ||
                setOf(rawIdx, scalarIdx, breathIdx).size != 3
            ) {
                close()
                enableMockFallback(
                    allowMock,
                    "입력 shape 조합을 해석할 수 없습니다(raw 4D / scalar ...x" +
                        "${AccelChannels.NUM_SCALARS} / breath ...x${AccelChannels.NUM_BREATH}): " +
                        shapes.joinToString(" / ") { it.joinToString(",") }
                )
                return
            }
            rawInputIndex = rawIdx
            scalarInputIndex = scalarIdx
            breathInputIndex = breathIdx

            // ── meta.json 계약 검증 ──────────────────────────────────────────
            // scalar_input 의 폭(마지막 차원)이 Kotlin 상수와 일치하는지 확인한다.
            val metaPath = MODEL_ASSET_PATH.removeSuffix(".tflite") + ".meta.json"
            try {
                val metaText = context.assets.open(metaPath).bufferedReader().use { it.readText() }
                val meta = parseMetaJson(metaText)
                val metaScalarWidth = meta?.getScalarInputWidth()
                if (metaScalarWidth != null) {
                    if (metaScalarWidth != AccelChannels.NUM_SCALARS) {
                        close()
                        val msg = ("meta.json scalar_input 폭 ${metaScalarWidth}가 " +
                            "AccelChannels.NUM_SCALARS ${AccelChannels.NUM_SCALARS}와 다릅니다. " +
                            "모델과 앱이 서로 다른 계약을 사용하고 있습니다 — " +
                            "ml/script/convert.py 로 다시 변환하세요.")
                        Log.e(TAG, msg)
                        if (!allowMock) throw IllegalStateException(msg)
                        enableMockFallback(allowMock, msg)
                        return
                    }
                    val contractVersion = meta.getContractVersion()
                    Log.d(TAG, "계약 검증 성공: contract_version=$contractVersion, " +
                        "scalar_width=$metaScalarWidth")
                }
            } catch (e: Exception) {
                // meta.json 이 없거나 파싱 실패 — 경고만 남기고 shape 검증으로 계속 진행한다.
                Log.w(TAG, "meta.json 검증 건너뜀 (${e::class.simpleName}): $metaPath")
            }

            val expectedRaw = intArrayOf(
                1, CONTEXT_LEN, AccelChannels.WINDOW_SIZE, AccelChannels.NUM_CHANNELS
            )
            val expectedScalar = intArrayOf(1, CONTEXT_LEN, AccelChannels.NUM_SCALARS)
            if (!shapes[rawIdx].contentEquals(expectedRaw) ||
                !shapes[scalarIdx].contentEquals(expectedScalar)
            ) {
                Log.e(
                    TAG,
                    "모델 입력 shape 불일치 — raw ${shapes[rawIdx].joinToString()} " +
                        "(기대 ${expectedRaw.joinToString()}), " +
                        "scalar ${shapes[scalarIdx].joinToString()} " +
                        "(기대 ${expectedScalar.joinToString()}). " +
                        "ml/script/convert.py 로 현재 구성에 맞게 다시 변환해야 합니다."
                )
                close()
                enableMockFallback(allowMock, "모델 입력 shape이 현재 구성과 다릅니다")
                return
            }

            isInitialized = true
            Log.d(TAG, "TFLite 모델 초기화 성공 (raw=#$rawIdx, scalar=#$scalarIdx)")
        } catch (e: Exception) {
            Log.e(TAG, "모델 인스턴스 초기화 에러", e)
            close()
            enableMockFallback(
                allowMock,
                "$MODEL_ASSET_PATH 를 로드할 수 없습니다 (${e::class.simpleName})"
            )
        }
    }

    // ── meta.json 파싱 (간단한 JSON 파서, 외부 의존성 없이) ──────────────────
    private fun parseMetaJson(text: String): Map<String, Any>? {
        try {
            // 간단한 JSON 객체 파싱 — scalar_input shape 과 contract_version 만 필요
            val map = mutableMapOf<String, Any>()
            val inputs = mutableListOf<Map<String, Any>>()
            var inInputs = false
            var inInput = false
            var currentInput = mutableMapOf<String, Any>()
            var currentShape = mutableListOf<Int>()
            var inShape = false
            var numBuf = StringBuilder()

            for (i in text.indices) {
                val c = text[i]
                when {
                    c == '"' -> {
                        if (inShape) {
                            // shape 안에 문자가 있으면 이상하지만 무시
                        } else {
                            val (key, rest) = readJsonString(text) { i }
                            val after = skipWhitespace(rest)
                            if (after.startsWith(":")) {
                                val valStart = skipWhitespace(after.drop(1))
                                when (key) {
                                    "contract_version" -> {
                                        val num = valStart.takeWhile { it.isDigit() }.toIntOrNull()
                                        if (num != null) map["contract_version"] = num
                                    }
                                    "name" -> {
                                        if (inInput) currentInput["name"] = key // already parsed
                                        val s = readJsonString(valStart) { 0 }.first
                                        if (inInput) currentInput["name"] = s
                                    }
                                    "scalar_input" -> {
                                        // shape 안에서 처리
                                    }
                                }
                            }
                        }
                    }
                    c == '[' -> {
                        if (inInput) {
                            inShape = true
                            currentShape = mutableListOf()
                            numBuf = StringBuilder()
                        }
                    }
                    c == ']' -> {
                        if (inShape) {
                            val num = numBuf.toString().trim().toIntOrNull()
                            if (num != null) currentShape.add(num)
                            inShape = false
                            if (inInput) currentInput["shape"] = currentShape.toList()
                        } else if (inInputs) {
                            // inputs 배열 종료
                            inInputs = false
                        }
                    }
                    c == '{' -> {
                        if (inInputs) {
                            inInput = true
                            currentInput = mutableMapOf()
                            currentShape = mutableListOf()
                        }
                    }
                    c == '}' -> {
                        if (inInput) {
                            inInput = false
                            if (currentInput.containsKey("name") && currentInput.containsKey("shape")) {
                                inputs.add(currentInput.toMap())
                            }
                        }
                    }
                    c == ',' -> {
                        if (inShape) {
                            val num = numBuf.toString().trim().toIntOrNull()
                            if (num != null) currentShape.add(num)
                            numBuf = StringBuilder()
                        }
                    }
                    c.isDigit() || c == '-' -> {
                        if (inShape) numBuf.append(c)
                    }
                    text.startsWith("\"inputs\"", i) -> {
                        // skip, handled by context
                    }
                }
            }
            map["inputs"] = inputs
            return map
        } catch (e: Exception) {
            return null
        }
    }

    private fun readJsonString(text: String, startIdx: () -> Int = { 0 }): Pair<String, String> {
        // Simplified: just find the next quote
        val sb = StringBuilder()
        var escaped = false
        for (j in startIdx() until text.length) {
            val c = text[j]
            if (escaped) {
                sb.append(c)
                escaped = false
            } else if (c == '\\') {
                escaped = true
            } else if (c == '"') {
                return sb.toString() to text.substring(j + 1)
            } else {
                sb.append(c)
            }
        }
        return sb.toString() to ""
    }

    private fun skipWhitespace(s: String): String = s.trimStart()

    private fun Map<String, Any>?.getScalarInputWidth(): Int? {
        val m = this ?: return null
        val inputs = m["inputs"] as? List<*> ?: return null
        for (item in inputs) {
            val map = item as? Map<*, *> ?: continue
            val name = map["name"] as? String ?: continue
            if (name == "scalar_input") {
                val shape = map["shape"] as? List<*> ?: return null
                return shape.lastOrNull() as? Int
            }
        }
        return null
    }

    private fun Map<String, Any>?.getContractVersion(): Int? = this?.get("contract_version") as? Int

    /**
     * 모델 로드가 실패했을 때 mock 모드로 넘어갈지 결정한다. [allowMock]이 false면(릴리즈 빌드)
     * 아무것도 하지 않으므로 기존 동작(측정 거부)이 그대로 유지된다.
     */
    private fun enableMockFallback(allowMock: Boolean, reason: String): Boolean {
        if (!allowMock) return false
        mockModeEnabled = true
        isInitialized = true
        Log.w(
            TAG,
            "⚠️ MOCK 수면단계 모드로 동작합니다 — 실제 추론이 아닙니다. 사유: $reason. " +
                "학습한 모델을 shared/src/commonMain/composeResources/files/sleep_model.tflite 에 " +
                "넣으면 자동으로 실제 추론으로 전환됩니다."
        )
        return true
    }

    /** TFLite 인터프리터를 닫고 상태를 초기화한다. */
    actual fun close() {
        interpreter?.close()
        interpreter = null
        isInitialized = false
        mockModeEnabled = false
        rawInputIndex = 0
        scalarInputIndex = 1
        breathInputIndex = 2
    }

    /** 인터프리터가 초기화되어 추론 가능한 상태인지 반환한다. */
    actual fun isReady() = mockModeEnabled || (isInitialized && interpreter != null)

    // ========================================================================
    // mock (모델이 없을 때의 개발용 경로)
    // ========================================================================

    /**
     * 실제 추론을 대신하는 결정론적 가짜 수면그래프. 상태를 두지 않고 입력만으로 계산하므로
     * 같은 입력이면 같은 결과가 나온다. time_feature 스칼라가 없으므로 raw 의 길이만 쓴다.
     */
    private fun mockStage(rawData: List<List<FloatArray>>): Int {
        // 컨텍스트에 쌓인 epoch 수를 가상 경과시간으로 쓴다(1 epoch = 30초).
        val elapsedMin = rawData.size * AccelChannels.EPOCH_SEC / 60.0 * MOCK_TIME_SCALE
        if (elapsedMin < MOCK_SLEEP_LATENCY_MIN) return CLASS_AWAKE
        val phase = 2.0 * PI * (elapsedMin - MOCK_SLEEP_LATENCY_MIN) / MOCK_CYCLE_MIN
        // 주기 앞쪽은 깊은수면, 뒤쪽은 REM — 실제 수면 구조의 대략적인 모양만 흉내 낸다.
        return when {
            cos(phase) > 0.5 -> CLASS_DEEP
            sin(phase) < -0.5 -> CLASS_REM
            else -> CLASS_LIGHT
        }
    }
}
