package com.soundsleeper.app.platform

import android.content.Context
import android.content.res.AssetManager
import android.util.Log
import org.json.JSONObject
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * TFLite 수면 단계 모델(`sleep_model.tflite` + `sleep_model.meta.json`, 입력 계약 6) 추론기.
 *
 * 입력 features (1, 252) float32 → 출력 probs (1, 4). 메타데이터의 contract_version·입력 폭을 확인하고,
 * 모델이 없거나 계약이 맞지 않으면 허용된 빌드에서만 mock 모드로 넘어간다.
 * 모델 생성: `python ml/script/feature_model.py tflite --model <json> ...`.
 */
actual class SleepStageClassifier {
    actual companion object {
        /** `ml/script/feature_model.py` 의 `N_FM_FEATURES` 와 같아야 한다. */
        actual const val N_FEATURES = 252

        /** 이 앱이 이해하는 입력 계약 버전(meta.json `contract_version`). */
        private const val CONTRACT_VERSION = 6

        /**
         * 모델 파일 경로. Compose Multiplatform 의 `composeResources/files/` 는 Android 빌드에서
         * **assets 아래 이 경로로 패키징**된다. AssetManager 로 메모리 매핑해 TFLite 에 바로 넘긴다.
         */
        private const val MODEL_ASSET_PATH =
            "composeResources/com.soundsleeper.app.resources/files/sleep_model.tflite"

        // ── mock 모드 상수 (실제 모델이 없을 때만 쓰임, mockModeEnabled 참고) ──────────────
        // SleepAnalyzer.indexToStage 의 매핑과 같아야 한다: 0=AWAKE, 1=LIGHT, 2=DEEP, 3=REM.
        private const val CLASS_AWAKE = 0
        private const val CLASS_LIGHT = 1
        private const val CLASS_DEEP = 2
        private const val CLASS_REM = 3

        /** 피처 행에서 time_feature(경과시간/8시간) 열 위치 — 스칼라 nohr 15열 중 6번째. */
        private const val FEATURE_TIME_IDX = 5

        /** 가짜 수면그래프의 시간 압축 배율. 18이면 실제 5분이 가상 90분(주기 1회)이 된다. */
        private const val MOCK_TIME_SCALE = 18.0

        /** 가상 수면주기 길이(분) — 실제 사람의 NREM/REM 주기와 같은 90분. */
        private const val MOCK_CYCLE_MIN = 90.0

        /** 가상 입면 잠복기(분). */
        private const val MOCK_SLEEP_LATENCY_MIN = 10.0

        private const val TAG = "SleepStageClassifier"
    }

    private var interpreter: Interpreter? = null
    private var isInitialized = false

    /**
     * 실제 TFLite 모델 없이 가짜 수면단계를 돌려주는 모드([isMockMode]로 조회).
     * [initialize]에 allowMock=true로 들어왔고 모델 로드가 실패했을 때만 켜진다.
     *
     * allowMock 은 AndroidModule 이 `isDebug || allowMockModelInRelease` 로 넘긴다. 즉 디버그 빌드와,
     * local.properties 에 `allow.mock.model.release=true` 를 두고 만든 **내부 테스트용 release 빌드**에서만
     * 켜질 수 있다. 켜지면 화면에 "테스트 데이터" 배너가 뜬다.
     */
    private var mockModeEnabled = false

    /** [mockModeEnabled] 조회용. AndroidTrackingManager가 최소 측정시간 임계값을 낮출 때 참조한다. */
    fun isMockMode() = mockModeEnabled

    // ========================================================================
    // 추론
    // ========================================================================

    actual fun classifyFeatures(features: List<DoubleArray>): List<FloatArray> {
        if (mockModeEnabled) return features.map { oneHot(mockStage(it)) }
        val interp = interpreter ?: throw IllegalStateException("모델이 초기화되지 않았습니다.")
        val input = ByteBuffer.allocateDirect(N_FEATURES * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
        val output = ByteBuffer.allocateDirect(AccelChannels.NUM_CLASSES * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
        return features.map { row ->
            require(row.size == N_FEATURES) { "피처 폭은 $N_FEATURES 이어야 합니다. (현재: ${row.size})" }
            input.rewind()
            for (v in row) input.putFloat(if (v.isFinite()) v.toFloat() else 0f)
            input.rewind()
            output.rewind()
            interp.run(input, output)
            output.rewind()
            FloatArray(AccelChannels.NUM_CLASSES) { output.float }
        }
    }

    /** [index] 클래스만 1인 확률 분포(mock 모드 출력용). */
    private fun oneHot(index: Int): FloatArray =
        FloatArray(AccelChannels.NUM_CLASSES) { if (it == index) 1f else 0f }

    // ========================================================================
    // 초기화
    // ========================================================================

    private fun loadModelFile(assetManager: AssetManager): ByteBuffer {
        val fd = assetManager.openFd(MODEL_ASSET_PATH)
        return FileInputStream(fd.fileDescriptor).channel
            .map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
    }

    /**
     * 모델을 로드하고 입력 계약을 검증한다 — 입력 1개, shape (1, [N_FEATURES]), meta contract_version 6.
     * 하나라도 다르면 초기화를 실패시킨다(허용 빌드에서는 mock 으로 넘어간다). 예전 딥모델(3입력)
     * .tflite 가 남아 있으면 여기서 걸린다.
     */
    fun initialize(context: Context, allowMock: Boolean = false) {
        if (isInitialized) return
        try {
            interpreter = Interpreter(loadModelFile(context.assets), Interpreter.Options().apply { setNumThreads(2) })
            val interp = interpreter!!
            interp.allocateTensors()

            val shape = if (interp.inputTensorCount == 1) interp.getInputTensor(0).shape() else null
            if (shape == null || !shape.contentEquals(intArrayOf(1, N_FEATURES))) {
                val msg = "모델 입력이 features (1, $N_FEATURES) 하나가 아닙니다 " +
                    "(입력 ${interp.inputTensorCount}개, shape ${shape?.joinToString()}). " +
                    "ml/script/feature_model.py tflite 로 만든 모델이어야 합니다."
                close()
                if (!enableMockFallback(allowMock, msg)) Log.e(TAG, msg)
                return
            }

            val metaPath = MODEL_ASSET_PATH.removeSuffix(".tflite") + ".meta.json"
            try {
                val meta = JSONObject(context.assets.open(metaPath).bufferedReader().use { it.readText() })
                val version = meta.optInt("contract_version", -1)
                if (version != CONTRACT_VERSION) {
                    val msg = "meta.json contract_version $version ≠ 앱 $CONTRACT_VERSION — 모델과 앱의 계약이 다릅니다."
                    close()
                    Log.e(TAG, msg)
                    if (!allowMock) throw IllegalStateException(msg)
                    enableMockFallback(allowMock, msg)
                    return
                }
                Log.d(TAG, "계약 검증 성공: contract_version=$version, model_type=${meta.optString("model_type")}")
            } catch (e: IllegalStateException) {
                throw e
            } catch (e: Exception) {
                // meta.json 이 없거나 파싱 실패 — shape 검증은 통과했으니 경고만 남긴다.
                Log.w(TAG, "meta.json 검증 건너뜀 (${e::class.simpleName}): $metaPath")
            }

            isInitialized = true
            Log.d(TAG, "TFLite 피처 모델 초기화 성공 (features=$N_FEATURES)")
        } catch (e: Exception) {
            Log.e(TAG, "모델 인스턴스 초기화 에러", e)
            close()
            enableMockFallback(allowMock, "$MODEL_ASSET_PATH 를 로드할 수 없습니다 (${e::class.simpleName})")
        }
    }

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
                "feature_model.py tflite 로 만든 모델을 shared/src/commonMain/composeResources/files/" +
                "sleep_model.tflite 에 넣으면 자동으로 실제 추론으로 전환됩니다."
        )
        return true
    }

    /** TFLite 인터프리터를 닫고 상태를 초기화한다. */
    actual fun close() {
        interpreter?.close()
        interpreter = null
        isInitialized = false
        mockModeEnabled = false
    }

    /** 인터프리터가 초기화되어 추론 가능한 상태인지 반환한다. */
    actual fun isReady() = mockModeEnabled || (isInitialized && interpreter != null)

    // ========================================================================
    // mock (모델이 없을 때의 개발용 경로)
    // ========================================================================

    /**
     * 실제 추론을 대신하는 결정론적 가짜 수면그래프. 피처 행의 time_feature(경과시간/8h)만 보고 정한다.
     */
    private fun mockStage(row: DoubleArray): Int {
        val elapsedMin = row.getOrElse(FEATURE_TIME_IDX) { 0.0 } * 8 * 60 * MOCK_TIME_SCALE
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
