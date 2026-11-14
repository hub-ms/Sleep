package com.soundsleeper.app.platform

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant

/**
 * Health Connect 로 스마트워치 심박을 읽는다.
 *
 * 왜 Health Connect 인가: 워치 제조사 SDK 를 각각 붙이지 않고 한 경로로 받을 수 있고,
 * 사용자가 이미 쓰는 워치(갤럭시·핏빗·가민 등)가 Health Connect 에 쓰기만 하면 된다.
 *
 * ⚠️ **없어도 앱은 돈다.** Health Connect 미설치·권한 거부·워치 미착용 전부
 * [read] 가 null 을 돌려주고, 모델은 `hr_available = 0` 으로 동작한다. 그게 지금까지
 * 측정해 온 경로(macro F1 0.4184)이고, 심박이 들어오면 0.52 이상으로 올라간다.
 */
class AndroidHeartRateSource(private val context: Context) : HeartRateSource {

    /**
     * Health Connect 클라이언트. 기기에 Health Connect 가 없으면 null 이다.
     *
     * `by lazy` 로 미루는 이유: 생성 시점에 `getSdkStatus` 를 호출하면 Health Connect 가
     * 없는 기기에서 앱 시작 경로가 느려지고, 측정을 안 하는 사용자에게는 영원히 쓸 일이 없다.
     */
    private val client: HealthConnectClient? by lazy {
        runCatching {
            if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
                HealthConnectClient.getOrCreate(context)
            } else {
                Log.i(TAG, "Health Connect 를 쓸 수 없는 기기입니다 — 심박 없이 동작합니다")
                null
            }
        }.getOrElse {
            Log.w(TAG, "Health Connect 초기화 실패 — 심박 없이 동작합니다", it)
            null
        }
    }

    /**
     * 권한이 있고 **실제로 데이타가 들어오는지**까지 확인한다.
     *
     * 권한만 보면 안 된다: 권한이 있어도 워치를 안 찬 밤에는 표본이 0건이다. 그러면
     * 모델에 "심박 있음"으로 알린 뒤 빈 값을 보내게 되고, 그건 학습 때 본 적 없는 입력이다.
     * 그래서 최근 [AVAILABILITY_LOOKBACK_MIN] 분을 실제로 조회해 표본 유무로 판단한다.
     */
    override suspend fun isAvailable(): Boolean {
        val c = client ?: return false
        val granted = runCatching {
            c.permissionController.getGrantedPermissions()
                .contains(HealthPermission.getReadPermission(HeartRateRecord::class))
        }.getOrDefault(false)
        if (!granted) return false
        val now = System.currentTimeMillis()
        return read(now - AVAILABILITY_LOOKBACK_MIN * 60_000L, now) != null
    }

    override suspend fun read(startEpochMillis: Long, endEpochMillis: Long): HeartRateSamples? {
        val c = client ?: return null
        if (endEpochMillis <= startEpochMillis) return null
        val range = TimeRangeFilter.between(
            Instant.ofEpochMilli(startEpochMillis),
            Instant.ofEpochMilli(endEpochMillis),
        )

        // HeartRateRecord 하나가 여러 표본(samples)을 담는다 — 레코드가 아니라 표본을 펴야 한다.
        val bpm = runCatching {
            c.readRecords(ReadRecordsRequest(HeartRateRecord::class, range))
                .records
                .flatMap { it.samples }
                .sortedBy { it.time }
                .map { it.beatsPerMinute.toFloat() }
        }.getOrElse {
            Log.w(TAG, "심박 조회 실패", it)
            return null
        }
        if (bpm.isEmpty()) return null

        // RMSSD 는 주는 기기만 준다. 여러 건이면 평균한다(에포크 하나에 보통 0~1건).
        // 실패해도 null 로 두고 계속한다 — 호출부가 bpm 차분으로 대리값을 만든다.
        val rmssd = runCatching {
            c.readRecords(ReadRecordsRequest(HeartRateVariabilityRmssdRecord::class, range))
                .records
                .map { it.heartRateVariabilityMillis }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.toFloat()
        }.getOrNull()

        return HeartRateSamples(bpm = bpm.toFloatArray(), rmssdMs = rmssd)
    }

    companion object {
        private const val TAG = "HeartRateSource"

        /** [isAvailable] 이 "데이타가 실제로 오는가"를 확인할 때 되돌아보는 분. */
        private const val AVAILABILITY_LOOKBACK_MIN = 30L

        /**
         * 측정 시작 전에 요청해야 하는 권한. 화면 쪽에서 Health Connect 권한 계약에 넘긴다.
         *
         * RMSSD 는 **선택**이다 — 거부돼도 bpm 만으로 동작한다. 지금 모델은 RMSSD 를
         * 입력으로 쓰지 않으므로(위 [HeartRateSamples.rmssdMs] 주석 참조) 거부돼도
         * 성능 차이가 없다. 나중에 MESA RR 간격을 쓰는 모델에서 쓰려고 미리 읽어 둔다.
         */
        val REQUIRED_PERMISSIONS = setOf(
            HealthPermission.getReadPermission(HeartRateRecord::class),
        )

        val OPTIONAL_PERMISSIONS = setOf(
            HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
        )
    }
}
