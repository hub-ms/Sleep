package com.somniwave.app.util

import com.somniwave.app.resources.Res
import com.somniwave.app.resources.advice_action_prefix
import com.somniwave.app.resources.advice_action_low_sleep_efficiency_1
import com.somniwave.app.resources.advice_action_low_sleep_efficiency_2
import com.somniwave.app.resources.advice_action_low_sleep_efficiency_3
import com.somniwave.app.resources.advice_action_long_sleep_latency_1
import com.somniwave.app.resources.advice_action_long_sleep_latency_2
import com.somniwave.app.resources.advice_action_frequent_awakening_1
import com.somniwave.app.resources.advice_action_frequent_awakening_2
import com.somniwave.app.resources.advice_action_frequent_awakening_3
import com.somniwave.app.resources.advice_action_noisy_environment_1
import com.somniwave.app.resources.advice_action_noisy_environment_2
import com.somniwave.app.resources.advice_action_noisy_environment_3
import com.somniwave.app.resources.advice_action_short_total_sleep_1
import com.somniwave.app.resources.advice_action_short_total_sleep_2
import com.somniwave.app.resources.advice_action_short_total_sleep_3
import com.somniwave.app.resources.advice_action_low_deep_sleep_1
import com.somniwave.app.resources.advice_action_low_deep_sleep_2
import com.somniwave.app.resources.advice_action_low_deep_sleep_3
import com.somniwave.app.resources.advice_action_efficiency_below_personal_baseline_1
import com.somniwave.app.resources.advice_action_efficiency_below_personal_baseline_2
import com.somniwave.app.resources.advice_action_latency_worsening_trend_1
import com.somniwave.app.resources.advice_action_latency_worsening_trend_2
import com.somniwave.app.resources.advice_action_noise_caused_awakening_1
import com.somniwave.app.resources.advice_action_noise_caused_awakening_2
import com.somniwave.app.resources.advice_action_weekday_pattern_latency_1
import com.somniwave.app.resources.advice_action_weekday_pattern_latency_2
import com.somniwave.app.resources.advice_action_weekend_bedtime_drift_1
import com.somniwave.app.resources.advice_action_weekend_bedtime_drift_2
import com.somniwave.app.resources.advice_efficiency_below_personal_baseline
import com.somniwave.app.resources.advice_frequent_awakening
import com.somniwave.app.resources.advice_good_night
import com.somniwave.app.resources.advice_insufficient_data
import com.somniwave.app.resources.advice_latency_worsening_trend
import com.somniwave.app.resources.advice_long_sleep_latency
import com.somniwave.app.resources.advice_low_deep_sleep
import com.somniwave.app.resources.advice_low_sleep_efficiency
import com.somniwave.app.resources.advice_noise_caused_awakening
import com.somniwave.app.resources.advice_noisy_environment
import com.somniwave.app.resources.advice_followup_improved
import com.somniwave.app.resources.advice_followup_not_improved
import com.somniwave.app.resources.advice_short_total_sleep
import com.somniwave.app.resources.advice_weekday_pattern_latency
import com.somniwave.app.resources.advice_weekend_bedtime_drift
import com.somniwave.app.resources.advice_efficiency_below_personal_baseline_2
import com.somniwave.app.resources.advice_efficiency_below_personal_baseline_3
import com.somniwave.app.resources.advice_efficiency_below_personal_baseline_4
import com.somniwave.app.resources.advice_frequent_awakening_2
import com.somniwave.app.resources.advice_frequent_awakening_3
import com.somniwave.app.resources.advice_frequent_awakening_4
import com.somniwave.app.resources.advice_good_night_2
import com.somniwave.app.resources.advice_good_night_3
import com.somniwave.app.resources.advice_good_night_4
import com.somniwave.app.resources.advice_insufficient_data_2
import com.somniwave.app.resources.advice_insufficient_data_3
import com.somniwave.app.resources.advice_insufficient_data_4
import com.somniwave.app.resources.advice_latency_worsening_trend_2
import com.somniwave.app.resources.advice_latency_worsening_trend_3
import com.somniwave.app.resources.advice_long_sleep_latency_2
import com.somniwave.app.resources.advice_long_sleep_latency_3
import com.somniwave.app.resources.advice_long_sleep_latency_4
import com.somniwave.app.resources.advice_low_deep_sleep_2
import com.somniwave.app.resources.advice_low_deep_sleep_3
import com.somniwave.app.resources.advice_low_deep_sleep_4
import com.somniwave.app.resources.advice_low_sleep_efficiency_2
import com.somniwave.app.resources.advice_low_sleep_efficiency_3
import com.somniwave.app.resources.advice_low_sleep_efficiency_4
import com.somniwave.app.resources.advice_noise_caused_awakening_2
import com.somniwave.app.resources.advice_noise_caused_awakening_3
import com.somniwave.app.resources.advice_noise_caused_awakening_4
import com.somniwave.app.resources.advice_noisy_environment_2
import com.somniwave.app.resources.advice_noisy_environment_3
import com.somniwave.app.resources.advice_noisy_environment_4
import com.somniwave.app.resources.advice_followup_improved_2
import com.somniwave.app.resources.advice_followup_improved_3
import com.somniwave.app.resources.advice_followup_improved_4
import com.somniwave.app.resources.advice_followup_not_improved_2
import com.somniwave.app.resources.advice_followup_not_improved_3
import com.somniwave.app.resources.advice_followup_not_improved_4
import com.somniwave.app.resources.advice_short_total_sleep_2
import com.somniwave.app.resources.advice_short_total_sleep_3
import com.somniwave.app.resources.advice_short_total_sleep_4
import com.somniwave.app.resources.advice_weekday_pattern_latency_2
import com.somniwave.app.resources.advice_weekday_pattern_latency_3
import com.somniwave.app.resources.advice_weekday_pattern_latency_4
import com.somniwave.app.resources.advice_weekend_bedtime_drift_2
import com.somniwave.app.resources.advice_weekend_bedtime_drift_3
import com.somniwave.app.resources.advice_weekend_bedtime_drift_4
import com.somniwave.app.resources.weekday_friday
import com.somniwave.app.resources.weekday_monday
import com.somniwave.app.resources.weekday_saturday
import com.somniwave.app.resources.weekday_sunday
import com.somniwave.app.resources.weekday_thursday
import com.somniwave.app.resources.weekday_tuesday
import com.somniwave.app.resources.weekday_wednesday
import com.somniwave.app.resources.advice_baseline_sample_note
import com.somniwave.app.resources.advice_vs_yesterday_similar
import com.somniwave.app.resources.advice_vs_yesterday_latency_better
import com.somniwave.app.resources.advice_vs_yesterday_latency_worse
import com.somniwave.app.resources.advice_vs_yesterday_wake_better
import com.somniwave.app.resources.advice_vs_yesterday_wake_worse
import com.somniwave.app.resources.advice_vs_yesterday_efficiency_better
import com.somniwave.app.resources.advice_vs_yesterday_efficiency_worse
import com.somniwave.app.resources.advice_vs_yesterday_score_better
import com.somniwave.app.resources.advice_vs_yesterday_score_worse
import com.somniwave.app.resources.advice_first_night_baseline
import com.somniwave.app.resources.advice_first_night_baseline_2
import com.somniwave.app.resources.advice_first_night_baseline_3
import com.somniwave.app.resources.advice_first_night_baseline_4
import com.somniwave.app.ui.report.ReportContract
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.math.roundToInt
/**
 * 하룻밤 리포트를 규칙(전역 임계값·개인 기준선)으로 판정해 조언할 거리(Finding)를 뽑는 엔진.
 * 판정은 기기에서 끝나고, 서버 LLM은 그 결과를 문장으로 다듬기만 한다.
 */
object SleepAdviceAnalyzer {
    /** 판정 종류. */
    enum class FindingCode {
        LOW_SLEEP_EFFICIENCY,
        LONG_SLEEP_LATENCY,
        FREQUENT_AWAKENING,
        NOISY_ENVIRONMENT,
        SHORT_TOTAL_SLEEP,
        LOW_DEEP_SLEEP,
        /** 전역 기준은 넘었지만, 본인의 최근 평균보다 눈에 띄게 낮은 경우. */
        EFFICIENCY_BELOW_PERSONAL_BASELINE,
        /** 오늘 잠드는 데 걸린 시간이 본인의 최근 평균보다 눈에 띄게 길어진 경우. */
        LATENCY_WORSENING_TREND,
        /** 각성 직전에 소음 스파이크가 있었던 경우([NoiseAwakeningCorrelator] 참고). */
        NOISE_CAUSED_AWAKENING,
        /** 오늘과 같은 요일엔 평소(전체 평균)보다 잠들기까지 유의미하게 오래 걸리는 패턴. */
        WEEKDAY_PATTERN_LATENCY,
        /** 주말 취침 시각이 평일보다 유의미하게 늦는 패턴. */
        WEEKEND_BEDTIME_DRIFT,
        /** 어제 가장 심각했던 문제의 지표가, 오늘 밤 유의미하게 나아진 경우. */
        ADVICE_FOLLOWUP_IMPROVED,
        /** 어제 가장 심각했던 문제의 지표가, 오늘 밤도 비슷하거나 더 나빠진 경우. */
        ADVICE_FOLLOWUP_NOT_IMPROVED,
        GOOD_NIGHT,
        INSUFFICIENT_DATA,
        /** 첫 기록(최근 기록도 어제 기록도 없음): 오늘 밤이 기준선이 된다고 알린다. 맨 앞에 둔다. */
        FIRST_NIGHT_BASELINE,
        /** 평균을 낼 만큼 기록이 없을 때 어제와 수치로 비교한다([Finding.comparison]). 맨 앞에 둔다. */
        YESTERDAY_COMPARISON,
    }

    /** [FindingCode.YESTERDAY_COMPARISON] 에서 비교한 지표. */
    enum class ComparisonMetric { LATENCY, WAKE_COUNT, EFFICIENCY, SCORE }

    /** 어제 대비 비교 결과. [metric] 이 null 이면 눈에 띄는 변화가 없었다. */
    data class Comparison(val metric: ComparisonMetric?, val improved: Boolean, val delta: Int)

    /** 판정의 심각도. 화면 정렬과 LLM 프롬프트 강조에 쓴다. */
    enum class Severity { INFO, WARNING, CRITICAL }

    /** 판정 하나(측정값, 기준값, 오프라인용 문구 포함). */
    data class Finding(
        val code: FindingCode,
        val severity: Severity,
        /** 실제 측정값. LLM 프롬프트에 그대로 넘기고, 오프라인 문구에도 쓴다. */
        val measured: Double,
        /** 비교 기준치(전역 규칙이면 고정 임계값, 개인 기준선 판정이면 baselineValue와 같음). */
        val threshold: Double,
        /** 네트워크가 없거나 호출이 실패했을 때 그대로 보여줄 문구(한국어 고정). */
        val fallbackText: String,
        /** 개인 기준선 판정일 때만 채워지는 "본인의 최근 평균". 전역 규칙 판정이면 null. */
        val baselineValue: Double? = null,
        /** 위 평균에 실제로 들어간 측정 일수. */
        val baselineSampleCount: Int? = null,
        /** WEEKDAY_PATTERN_LATENCY 에서만 채워지는, 해당 요일의 ISO 번호(1=월 ~ 7=일). */
        val dayOfWeekIsoNumber: Int? = null,
        /** YESTERDAY_COMPARISON 에서만 채워지는 어제 대비 결과. */
        val comparison: Comparison? = null,
    ) {
        /**
         * [fallbackText] 는 테스트와 서버 전송 로직의 안정성을 위해 한국어로 고정해 둔다.
         * 실제 화면에 보여줄 번역된 문구는 code 와 measured 값으로부터 여기서 다시 만든다.
         *
         * 같은 판정이 며칠 이어져도 질리지 않게 판정마다 문구가 여러 개다. [variantSeed] 는 그 밤을
         * 가리키는 값(보통 기상일의 epoch day)이라, 같은 밤의 리포트는 다시 열어도 같은 문구가 나오고
         * 다음 밤엔 다른 문구가 나온다.
         */
        suspend fun localizedFallbackText(variantSeed: Int = 0, previousSeed: Int? = null): String {
            // 사실·이유(판정 문구) 뒤에 오늘 밤 해 볼 만한 일을 한 문장으로 이어 붙인다(목록처럼 끊지 않는다).
            val action = actionVariants(code).takeIf { it.isNotEmpty() }?.let { list ->
                getString(Res.string.advice_action_prefix, getString(list[adviceVariantIndex(code, variantSeed, list.size, previousSeed)]))
            }
            val body = localizedFindingText(variantSeed, previousSeed)
            return if (action == null) body else "$body $action"
        }

        private suspend fun localizedFindingText(variantSeed: Int, previousSeed: Int?): String {
            if (code == FindingCode.YESTERDAY_COMPARISON) return localizedComparisonText()
            val res = adviceVariantFor(code, variantSeed, previousSeed)
            return when (code) {
                FindingCode.SHORT_TOTAL_SLEEP ->
                    getString(res, (measured / 60).toInt(), (measured % 60).toInt())
                FindingCode.EFFICIENCY_BELOW_PERSONAL_BASELINE,
                FindingCode.LATENCY_WORSENING_TREND -> {
                    val text = getString(res, measured.toInt(), baselineValue?.toInt() ?: 0)
                    // 아직 7일이 안 된 평균이면 몇 번의 기록과 비교했는지 밝힌다(체험 첫 주).
                    val samples = baselineSampleCount ?: 0
                    if (samples in 1..<FULL_BASELINE_SAMPLES) "$text ${getString(Res.string.advice_baseline_sample_note, samples)}" else text
                }
                FindingCode.WEEKDAY_PATTERN_LATENCY ->
                    getString(
                        res,
                        getString(weekdayNameRes(dayOfWeekIsoNumber ?: 1)),
                        measured.toInt(),
                        baselineValue?.toInt() ?: 0,
                    )
                FindingCode.ADVICE_FOLLOWUP_IMPROVED,
                FindingCode.ADVICE_FOLLOWUP_NOT_IMPROVED,
                FindingCode.INSUFFICIENT_DATA,
                FindingCode.FIRST_NIGHT_BASELINE,
                FindingCode.GOOD_NIGHT -> getString(res)
                else -> getString(res, measured.toInt())
            }
        }

        private suspend fun localizedComparisonText(): String {
            val c = comparison ?: return getString(Res.string.advice_vs_yesterday_similar)
            val res = when (c.metric) {
                null -> return getString(Res.string.advice_vs_yesterday_similar)
                ComparisonMetric.LATENCY -> if (c.improved) Res.string.advice_vs_yesterday_latency_better else Res.string.advice_vs_yesterday_latency_worse
                ComparisonMetric.WAKE_COUNT -> if (c.improved) Res.string.advice_vs_yesterday_wake_better else Res.string.advice_vs_yesterday_wake_worse
                ComparisonMetric.EFFICIENCY -> if (c.improved) Res.string.advice_vs_yesterday_efficiency_better else Res.string.advice_vs_yesterday_efficiency_worse
                ComparisonMetric.SCORE -> if (c.improved) Res.string.advice_vs_yesterday_score_better else Res.string.advice_vs_yesterday_score_worse
            }
            return getString(res, c.delta)
        }
    }

    /** 판정별 "오늘 밤 해 볼 것" 행동 문장 후보. 칭찬·안내·전날 피드백 판정은 붙이지 않는다. */
    internal fun actionVariants(code: FindingCode): List<StringResource> = when (code) {
        FindingCode.LOW_SLEEP_EFFICIENCY -> listOf(Res.string.advice_action_low_sleep_efficiency_1, Res.string.advice_action_low_sleep_efficiency_2, Res.string.advice_action_low_sleep_efficiency_3)
        FindingCode.LONG_SLEEP_LATENCY -> listOf(Res.string.advice_action_long_sleep_latency_1, Res.string.advice_action_long_sleep_latency_2)
        FindingCode.FREQUENT_AWAKENING -> listOf(Res.string.advice_action_frequent_awakening_1, Res.string.advice_action_frequent_awakening_2, Res.string.advice_action_frequent_awakening_3)
        FindingCode.NOISY_ENVIRONMENT -> listOf(Res.string.advice_action_noisy_environment_1, Res.string.advice_action_noisy_environment_2, Res.string.advice_action_noisy_environment_3)
        FindingCode.SHORT_TOTAL_SLEEP -> listOf(Res.string.advice_action_short_total_sleep_1, Res.string.advice_action_short_total_sleep_2, Res.string.advice_action_short_total_sleep_3)
        FindingCode.LOW_DEEP_SLEEP -> listOf(Res.string.advice_action_low_deep_sleep_1, Res.string.advice_action_low_deep_sleep_2, Res.string.advice_action_low_deep_sleep_3)
        FindingCode.EFFICIENCY_BELOW_PERSONAL_BASELINE -> listOf(Res.string.advice_action_efficiency_below_personal_baseline_1, Res.string.advice_action_efficiency_below_personal_baseline_2)
        FindingCode.LATENCY_WORSENING_TREND -> listOf(Res.string.advice_action_latency_worsening_trend_1, Res.string.advice_action_latency_worsening_trend_2)
        FindingCode.NOISE_CAUSED_AWAKENING -> listOf(Res.string.advice_action_noise_caused_awakening_1, Res.string.advice_action_noise_caused_awakening_2)
        FindingCode.WEEKDAY_PATTERN_LATENCY -> listOf(Res.string.advice_action_weekday_pattern_latency_1, Res.string.advice_action_weekday_pattern_latency_2)
        FindingCode.WEEKEND_BEDTIME_DRIFT -> listOf(Res.string.advice_action_weekend_bedtime_drift_1, Res.string.advice_action_weekend_bedtime_drift_2)
        FindingCode.ADVICE_FOLLOWUP_IMPROVED,
        FindingCode.ADVICE_FOLLOWUP_NOT_IMPROVED,
        FindingCode.INSUFFICIENT_DATA,
        FindingCode.FIRST_NIGHT_BASELINE,
        FindingCode.YESTERDAY_COMPARISON,
        FindingCode.GOOD_NIGHT -> emptyList()
    }

    /** 판정별 문구 후보. 첫 번째가 원래 문구다. */
    internal fun adviceVariants(code: FindingCode): List<StringResource> = when (code) {
        FindingCode.LOW_SLEEP_EFFICIENCY -> listOf(Res.string.advice_low_sleep_efficiency, Res.string.advice_low_sleep_efficiency_2, Res.string.advice_low_sleep_efficiency_3, Res.string.advice_low_sleep_efficiency_4)
        FindingCode.LONG_SLEEP_LATENCY -> listOf(Res.string.advice_long_sleep_latency, Res.string.advice_long_sleep_latency_2, Res.string.advice_long_sleep_latency_3, Res.string.advice_long_sleep_latency_4)
        FindingCode.FREQUENT_AWAKENING -> listOf(Res.string.advice_frequent_awakening, Res.string.advice_frequent_awakening_2, Res.string.advice_frequent_awakening_3, Res.string.advice_frequent_awakening_4)
        FindingCode.NOISY_ENVIRONMENT -> listOf(Res.string.advice_noisy_environment, Res.string.advice_noisy_environment_2, Res.string.advice_noisy_environment_3, Res.string.advice_noisy_environment_4)
        FindingCode.SHORT_TOTAL_SLEEP -> listOf(Res.string.advice_short_total_sleep, Res.string.advice_short_total_sleep_2, Res.string.advice_short_total_sleep_3, Res.string.advice_short_total_sleep_4)
        FindingCode.LOW_DEEP_SLEEP -> listOf(Res.string.advice_low_deep_sleep, Res.string.advice_low_deep_sleep_2, Res.string.advice_low_deep_sleep_3, Res.string.advice_low_deep_sleep_4)
        FindingCode.EFFICIENCY_BELOW_PERSONAL_BASELINE -> listOf(Res.string.advice_efficiency_below_personal_baseline, Res.string.advice_efficiency_below_personal_baseline_2, Res.string.advice_efficiency_below_personal_baseline_3, Res.string.advice_efficiency_below_personal_baseline_4)
        FindingCode.LATENCY_WORSENING_TREND -> listOf(Res.string.advice_latency_worsening_trend, Res.string.advice_latency_worsening_trend_2, Res.string.advice_latency_worsening_trend_3)
        FindingCode.NOISE_CAUSED_AWAKENING -> listOf(Res.string.advice_noise_caused_awakening, Res.string.advice_noise_caused_awakening_2, Res.string.advice_noise_caused_awakening_3, Res.string.advice_noise_caused_awakening_4)
        FindingCode.WEEKDAY_PATTERN_LATENCY -> listOf(Res.string.advice_weekday_pattern_latency, Res.string.advice_weekday_pattern_latency_2, Res.string.advice_weekday_pattern_latency_3, Res.string.advice_weekday_pattern_latency_4)
        FindingCode.WEEKEND_BEDTIME_DRIFT -> listOf(Res.string.advice_weekend_bedtime_drift, Res.string.advice_weekend_bedtime_drift_2, Res.string.advice_weekend_bedtime_drift_3, Res.string.advice_weekend_bedtime_drift_4)
        FindingCode.ADVICE_FOLLOWUP_IMPROVED -> listOf(Res.string.advice_followup_improved, Res.string.advice_followup_improved_2, Res.string.advice_followup_improved_3, Res.string.advice_followup_improved_4)
        FindingCode.ADVICE_FOLLOWUP_NOT_IMPROVED -> listOf(Res.string.advice_followup_not_improved, Res.string.advice_followup_not_improved_2, Res.string.advice_followup_not_improved_3, Res.string.advice_followup_not_improved_4)
        FindingCode.INSUFFICIENT_DATA -> listOf(Res.string.advice_insufficient_data, Res.string.advice_insufficient_data_2, Res.string.advice_insufficient_data_3, Res.string.advice_insufficient_data_4)
        FindingCode.GOOD_NIGHT -> listOf(Res.string.advice_good_night, Res.string.advice_good_night_2, Res.string.advice_good_night_3, Res.string.advice_good_night_4)
        FindingCode.FIRST_NIGHT_BASELINE -> listOf(Res.string.advice_first_night_baseline, Res.string.advice_first_night_baseline_2, Res.string.advice_first_night_baseline_3, Res.string.advice_first_night_baseline_4)
        // 지표·방향별 문장은 localizedComparisonText 가 고른다. 수치가 밤마다 달라 문구 변형은 두지 않는다.
        FindingCode.YESTERDAY_COMPARISON -> listOf(Res.string.advice_vs_yesterday_similar)
    }

    /**
     * [seed] 로 문구 후보 번호를 고른다. 판정 순번을 더해, 같은 밤에 여러 판정이 나와도
     * 모두 같은 번호의 문구로 쏠리지 않게 한다.
     */
    internal fun adviceVariantIndex(code: FindingCode, seed: Int, size: Int): Int =
        ((seed + code.ordinal) % size + size) % size

    /**
     * 직전에 기록한 밤([previousSeed])과 같은 문구가 나오면 다음 문구로 넘긴다. 날짜만으로 고르면 며칠 건너
     * 기록했을 때(예: 4일 간격) 연달아 본 두 리포트에 같은 문구가 나왔다. 같은 밤은 늘 같은 결과다.
     */
    internal fun adviceVariantIndex(code: FindingCode, seed: Int, size: Int, previousSeed: Int?): Int {
        val index = adviceVariantIndex(code, seed, size)
        if (previousSeed == null || previousSeed == seed || size < 2) return index
        return if (index == adviceVariantIndex(code, previousSeed, size)) (index + 1) % size else index
    }

    private fun adviceVariantFor(code: FindingCode, seed: Int, previousSeed: Int?): StringResource {
        val list = adviceVariants(code)
        return list[adviceVariantIndex(code, seed, list.size, previousSeed)]
    }

    /**
     * 자정을 넘긴 취침은 "하루의 이른 시각"이 아니라 "그 밤의 늦은 시각"이다 — 00~11시대는
     * +24시간을 더해 전날 저녁~새벽을 하나의 축으로 이어 비교한다.
     */
    private fun bedMinutesIntoNight(bedTime: LocalDateTime): Int =
        bedTime.hour * 60 + bedTime.minute + if (bedTime.hour < 12) 24 * 60 else 0

    /** ISO 요일 번호(1=월 ~ 7=일)를 로케일에 맞는 요일 이름 리소스로 바꾼다. */
    private fun weekdayNameRes(isoDayNumber: Int): StringResource = when (isoDayNumber) {
        1 -> Res.string.weekday_monday
        2 -> Res.string.weekday_tuesday
        3 -> Res.string.weekday_wednesday
        4 -> Res.string.weekday_thursday
        5 -> Res.string.weekday_friday
        6 -> Res.string.weekday_saturday
        else -> Res.string.weekday_sunday
    }

    // ── 기준치 ────────────────────────────────────────────────
    private const val MIN_SLEEP_EFFICIENCY_PERCENT = 85.0
    private const val MAX_SLEEP_LATENCY_MINUTES = 30.0
    private const val MAX_WAKE_COUNT = 3.0
    private const val MAX_NIGHT_NOISE_DB = 45.0
    private const val MIN_TOTAL_SLEEP_MINUTES = 7 * 60.0
    private const val MIN_DEEP_SLEEP_RATIO = 0.13

    // ── 개인 기준선 비교 ──────────────────────────────────────
    /**
     * 이보다 적은 날수의 평균이면 아직 "본인 평균"이라 부를 만큼 안정적이지 않다고 본다.
     * 12-08: 7 → 3. 7일이면 무료체험이 끝나야 처음 나와서, 체험 중에 "내 수면과 비교"를 겪을 수 없었다.
     * 3~6일 평균은 문구에 몇 번의 기록과 비교했는지 밝힌다([FULL_BASELINE_SAMPLES]).
     */
    private const val MIN_PERSONAL_BASELINE_SAMPLES = 3
    /** 이만큼 쌓이면 "최근 평균"이라고만 쓴다. */
    private const val FULL_BASELINE_SAMPLES = 7

    // ── 어제 대비(평균을 낼 수 없는 첫 주) ──────────────────────────
    /** 지표별로 이 미만의 변화는 측정 잡음으로 보고 "비슷했어요"로 묶는다. */
    private const val VS_YESTERDAY_LATENCY_MIN = 5.0
    private const val VS_YESTERDAY_WAKE_MIN = 1.0
    private const val VS_YESTERDAY_EFFICIENCY_MIN = 3.0
    private const val VS_YESTERDAY_SCORE_MIN = 3.0
    /** 오늘 효율이 본인 평균보다 이만큼(%p) 이상 낮아야 "눈에 띄게" 낮다고 본다. */
    private const val PERSONAL_EFFICIENCY_DROP_THRESHOLD_PP = 10.0
    /** 오늘 지연이 본인 평균보다 이만큼(분) 이상 길어야 "눈에 띄게" 길다고 본다. */
    private const val PERSONAL_LATENCY_WORSENING_THRESHOLD_MINUTES = 15.0

    /** 요일 패턴 판정에 필요한 최소 표본(해당 요일 데이터 수 / 평일·주말 각각). */
    private const val MIN_WEEKDAY_PATTERN_SAMPLES = 3
    /** 오늘과 같은 요일의 평균 지연이 전체 평균보다 이만큼(분) 이상 길어야 "패턴"으로 본다. */
    private const val WEEKDAY_LATENCY_PATTERN_THRESHOLD_MINUTES = 15.0
    /** 주말 취침이 평일보다 이만큼(분) 이상 늦어야 "패턴"으로 본다. */
    private const val WEEKEND_BEDTIME_DRIFT_THRESHOLD_MINUTES = 45.0

    /**
     * 조언 연속성 판정에서, 이 정도 미만의 변화는 "나아졌다/그대로다"를 가르기엔 측정
     * 노이즈에 더 가깝다고 보고 아예 판정하지 않는다. 지표 종류별로 단위가 다르므로
     * 코드별로 다른 값을 둔다.
     */
    private val FOLLOWUP_NOISE_FLOOR = mapOf(
        FindingCode.LOW_SLEEP_EFFICIENCY to 3.0,
        FindingCode.EFFICIENCY_BELOW_PERSONAL_BASELINE to 3.0,
        FindingCode.LONG_SLEEP_LATENCY to 5.0,
        FindingCode.LATENCY_WORSENING_TREND to 5.0,
        FindingCode.WEEKDAY_PATTERN_LATENCY to 5.0,
        FindingCode.FREQUENT_AWAKENING to 1.0,
        FindingCode.NOISY_ENVIRONMENT to 3.0,
        FindingCode.NOISE_CAUSED_AWAKENING to 3.0,
        FindingCode.SHORT_TOTAL_SLEEP to 15.0,
        FindingCode.LOW_DEEP_SLEEP to 3.0,
    )

    /**
     * [code]가 가리키는 문제가 오늘 밤의 어느 실측값에 대응하는지, 그리고 그 값은 클수록
     * 좋은지(efficiency, deepRatio, sleepMinutes) 작을수록 좋은지(latency, wakeCount, noise)를
     * 돌려준다. 밤 단위로 비교할 수 없는 코드(WEEKEND_BEDTIME_DRIFT 등)는 null.
     */
    private fun todayMetricFor(
        code: FindingCode,
        data: ReportContract.ReportData,
        efficiency: Double,
        deepRatioPercent: Double,
    ): Pair<Double, Boolean>? = when (code) {
        FindingCode.LOW_SLEEP_EFFICIENCY, FindingCode.EFFICIENCY_BELOW_PERSONAL_BASELINE ->
            efficiency to true
        FindingCode.LONG_SLEEP_LATENCY, FindingCode.LATENCY_WORSENING_TREND, FindingCode.WEEKDAY_PATTERN_LATENCY ->
            data.sleepLatencyMinutes to false
        FindingCode.FREQUENT_AWAKENING -> data.wakeCount.toDouble() to false
        FindingCode.NOISY_ENVIRONMENT, FindingCode.NOISE_CAUSED_AWAKENING -> data.avgNoise.toDouble() to false
        FindingCode.SHORT_TOTAL_SLEEP -> data.sleepMinutes to true
        FindingCode.LOW_DEEP_SLEEP -> deepRatioPercent to true
        else -> null
    }

    /** 리포트를 판정한다. 최근 평균·한 달 집계·전날 판정을 주면 개인 기준선·요일 패턴·전날 대비 판정도 함께 한다. */
    fun analyze(
        data: ReportContract.ReportData,
        recentAverage: ReportContract.ReportData? = null,
        recentSampleCount: Int = 0,
        /** 요일 패턴 판정에 쓰는 더 긴 기간(예: 28일) 집계. 짧은 [recentAverage]와는 별도 창. */
        monthlyContext: ReportContract.ReportData? = null,
        /**
         * 전날 밤의 판정 결과(같은 함수를 전날 데이터로 호출한 결과를 그대로 넘기면 된다).
         * "어제 가장 심각했던 문제가 오늘은 어땠는지"를 짚는 데만 쓴다 — 새 저장소 없이
         * 이미 저장된 전날 세션에서 그때그때 다시 계산한다.
         */
        yesterdayFindings: List<Finding>? = null,
        /**
         * 어제 밤 리포트. 최근 평균을 낼 만큼([MIN_PERSONAL_BASELINE_SAMPLES]) 기록이 없을 때 어제와 수치로 비교한다.
         */
        yesterday: ReportContract.ReportData? = null,
        /**
         * 리포트 화면용 판정이면 true: 첫 기록 안내·어제 대비 비교를 맨 앞에 붙인다.
         * [yesterdayFindings] 를 만들려고 어제 밤을 다시 판정할 때는 false 로 둔다.
         */
        includeComparisonIntro: Boolean = false,
    ): List<Finding> {
        val findings = mutableListOf<Finding>()

        val totalMinutes = data.awakeMinutes + data.lightMinutes + data.deepMinutes + data.remMinutes
        val efficiency = if (totalMinutes > 0) data.sleepMinutes / totalMinutes * 100 else 0.0

        if (totalMinutes > 0 && efficiency < MIN_SLEEP_EFFICIENCY_PERCENT) {
            findings += Finding(
                code = FindingCode.LOW_SLEEP_EFFICIENCY,
                severity = if (efficiency < 75) Severity.CRITICAL else Severity.WARNING,
                measured = efficiency,
                threshold = MIN_SLEEP_EFFICIENCY_PERCENT,
                fallbackText = "침대에 누워 있던 시간 중 실제로 잠든 비율이 대략 ${efficiency.toInt()}% 정도로 보여요. " +
                    "85% 이상이 권장 범위입니다. 잠이 오지 않을 때는 잠시 침대에서 벗어났다가 " +
                    "졸릴 때 다시 눕는 편이 도움이 됩니다."
            )
        }

        if (data.sleepLatencyMinutes > MAX_SLEEP_LATENCY_MINUTES) {
            findings += Finding(
                code = FindingCode.LONG_SLEEP_LATENCY,
                severity = Severity.WARNING,
                measured = data.sleepLatencyMinutes,
                threshold = MAX_SLEEP_LATENCY_MINUTES,
                fallbackText = "잠드는 데 대략 ${data.sleepLatencyMinutes.toInt()}분 정도 걸린 것으로 보여요. " +
                    "30분 이상 걸리는 날이 반복되면 잠들기 1시간 전 화면 밝기를 낮추고 " +
                    "카페인을 피하는 것이 좋습니다."
            )
        }

        if (data.wakeCount > MAX_WAKE_COUNT) {
            findings += Finding(
                code = FindingCode.FREQUENT_AWAKENING,
                severity = Severity.WARNING,
                measured = data.wakeCount.toDouble(),
                threshold = MAX_WAKE_COUNT,
                fallbackText = "밤중에 대략 ${data.wakeCount}번 깬 것으로 보여요. 자주 깬다면 " +
                    "잠들기 전 수분 섭취와 방 온도를 함께 살펴보세요."
            )
        }

        if (data.avgNoise > MAX_NIGHT_NOISE_DB) {
            findings += Finding(
                code = FindingCode.NOISY_ENVIRONMENT,
                severity = Severity.WARNING,
                measured = data.avgNoise.toDouble(),
                threshold = MAX_NIGHT_NOISE_DB,
                fallbackText = "밤사이 평균 소음이 ${data.avgNoise.toInt()}dB로 권장치(45dB)보다 높았어요. " +
                    "창문을 닫거나, 음악 탭에서 백색소음·수면음악을 틀어두면 깨는 횟수를 줄일 수 있어요."
            )
        }

        // 밤 전체 평균 소음은 괜찮아도, 특정 각성 직전에 소음 스파이크가 있었다면 그 자체가
        // 더 구체적이고 설득력 있는 신호다(평균으로는 가려지는 한 순간의 인과 관계).
        val loudestNoiseAwakening = NoiseAwakeningCorrelator.findMatches(data).maxByOrNull { it.noiseDb }
        if (loudestNoiseAwakening != null) {
            findings += Finding(
                code = FindingCode.NOISE_CAUSED_AWAKENING,
                severity = Severity.INFO,
                measured = loudestNoiseAwakening.noiseDb.toDouble(),
                threshold = NoiseAwakeningCorrelator.spikeThresholdDb(data).toDouble(),
                fallbackText = "자는 중 ${loudestNoiseAwakening.noiseDb.toInt()}dB의 소음이 있었고, 그 직후 깬 것으로 " +
                    "보여요. 소음이 각성의 원인이었을 수 있어요 — 음악 탭에서 백색소음을 틀어두면 " +
                    "다음엔 덜 깰 수 있어요.",
            )
        }

        if (data.sleepMinutes in 1.0..<MIN_TOTAL_SLEEP_MINUTES) {
            findings += Finding(
                code = FindingCode.SHORT_TOTAL_SLEEP,
                severity = if (data.sleepMinutes < 5 * 60) Severity.CRITICAL else Severity.WARNING,
                measured = data.sleepMinutes,
                threshold = MIN_TOTAL_SLEEP_MINUTES,
                fallbackText = "총 수면 시간은 대략 ${(data.sleepMinutes / 60).toInt()}시간 " +
                    "${(data.sleepMinutes % 60).toInt()}분 정도로 보여요. 성인 권장 수면은 7시간 이상입니다. " +
                    "알람 탭에서 기상 시각을 조금 늦춰보는 것도 방법이에요."
            )
        }

        val deepRatio = if (data.sleepMinutes > 0) data.deepMinutes / data.sleepMinutes else 0.0
        if (data.sleepMinutes > 0 && deepRatio < MIN_DEEP_SLEEP_RATIO) {
            findings += Finding(
                code = FindingCode.LOW_DEEP_SLEEP,
                severity = Severity.INFO,
                measured = deepRatio * 100,
                threshold = MIN_DEEP_SLEEP_RATIO * 100,
                fallbackText = "깊은 잠 비율은 대략 ${(deepRatio * 100).toInt()}% 정도로 낮은 편으로 보여요. " +
                    "알람 탭에서 기상 시각을 규칙적으로 맞춰두고, 낮 시간엔 가벼운 운동을 하면 " +
                    "깊은 잠을 늘리는 데 도움이 됩니다."
            )
        }

        // ── 개인 기준선 비교 ──────────────────────────────────────
        // 전역 기준(위)은 이미 통과했더라도, 본인의 최근 평균과 비교하면 눈에 띄게 나쁜
        // 밤일 수 있다. 표본이 충분히 쌓였을 때만(그래야 "평균"이라 부를 만하다) 본다.
        if (recentAverage != null && recentSampleCount >= MIN_PERSONAL_BASELINE_SAMPLES) {
            val baselineTotalMinutes = recentAverage.awakeMinutes + recentAverage.lightMinutes +
                recentAverage.deepMinutes + recentAverage.remMinutes
            if (totalMinutes > 0 && baselineTotalMinutes > 0) {
                // recentAverage 의 분(分) 필드들은 기간 "합계"다(ReportViewModel.loadPeriodReportData
                // 참고) — 합계 대 합계 비율을 내면 결국 기간 가중평균 효율이 나온다.
                val baselineEfficiency = recentAverage.sleepMinutes / baselineTotalMinutes * 100
                if (baselineEfficiency - efficiency >= PERSONAL_EFFICIENCY_DROP_THRESHOLD_PP) {
                    findings += Finding(
                        code = FindingCode.EFFICIENCY_BELOW_PERSONAL_BASELINE,
                        severity = Severity.INFO,
                        measured = efficiency,
                        threshold = baselineEfficiency,
                        baselineValue = baselineEfficiency,
                        baselineSampleCount = recentSampleCount,
                        fallbackText = "오늘 수면 효율은 대략 ${efficiency.toInt()}%로, 최근 ${recentSampleCount}일 평균" +
                            "(${baselineEfficiency.toInt()}%)보다 낮은 편으로 보여요. 평소와 다른 일이 있었는지 돌이켜보면 도움이 될 거예요.",
                    )
                }
            }

            // sleepLatencyMinutes 는 recentAverage 에서도 이미 "일별 평균"이라 그대로 비교할 수 있다.
            val baselineLatency = recentAverage.sleepLatencyMinutes
            if (data.sleepLatencyMinutes - baselineLatency >= PERSONAL_LATENCY_WORSENING_THRESHOLD_MINUTES) {
                findings += Finding(
                    code = FindingCode.LATENCY_WORSENING_TREND,
                    severity = Severity.INFO,
                    measured = data.sleepLatencyMinutes,
                    threshold = baselineLatency,
                    baselineValue = baselineLatency,
                    baselineSampleCount = recentSampleCount,
                    fallbackText = "오늘은 잠드는 데 대략 ${data.sleepLatencyMinutes.toInt()}분 정도 걸린 것으로 보여요. 최근 " +
                        "${recentSampleCount}일 평균(${baselineLatency.toInt()}분)보다 오래 걸린 편이에요.",
                )
            }
        }

        // ── 요일 패턴(평일/주말, 특정 요일) ──────────────────────────
        // recentAverage(짧은 창, 7일)로는 "요일"이라는 신호를 잡을 표본이 안 된다 — 더 긴
        // monthlyContext(예: 28일)가 있을 때만 본다. 경쟁 앱의 "오늘 vs 평균" 비교를 넘어,
        // "당신은 이 요일에 유독 그렇다"는 패턴까지 짚는 지점.
        if (monthlyContext != null) {
            val todayWeekday = data.bedTime.dayOfWeek

            val latencyByDate = monthlyContext.dailySleepLatencyMinutes
            val todayWeekdayLatencies = latencyByDate.filterKeys { it.dayOfWeek == todayWeekday }.values
            if (todayWeekdayLatencies.size >= MIN_WEEKDAY_PATTERN_SAMPLES && latencyByDate.isNotEmpty()) {
                val todayWeekdayAvg = todayWeekdayLatencies.average()
                val overallAvg = latencyByDate.values.average()
                if (todayWeekdayAvg - overallAvg >= WEEKDAY_LATENCY_PATTERN_THRESHOLD_MINUTES) {
                    findings += Finding(
                        code = FindingCode.WEEKDAY_PATTERN_LATENCY,
                        severity = Severity.INFO,
                        measured = todayWeekdayAvg,
                        threshold = overallAvg,
                        baselineValue = overallAvg,
                        baselineSampleCount = latencyByDate.size,
                        dayOfWeekIsoNumber = todayWeekday.isoDayNumber,
                        fallbackText = "이 요일엔 유독 잠드는 데 오래 걸리는 편으로 보여요(평균 대략 ${todayWeekdayAvg.toInt()}분, " +
                            "전체 평균은 대략 ${overallAvg.toInt()}분). 그 요일에 특별히 다른 습관이 있는지 살펴보세요.",
                    )
                }
            }

            val weekendDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
            val (weekendDates, weekdayDates) = monthlyContext.dailyBedTimes.keys
                .partition { it.dayOfWeek in weekendDays }
            if (weekendDates.size >= MIN_WEEKDAY_PATTERN_SAMPLES && weekdayDates.size >= MIN_WEEKDAY_PATTERN_SAMPLES) {
                val weekendAvg = weekendDates.map { bedMinutesIntoNight(monthlyContext.dailyBedTimes[it]!!) }.average()
                val weekdayAvg = weekdayDates.map { bedMinutesIntoNight(monthlyContext.dailyBedTimes[it]!!) }.average()
                val drift = weekendAvg - weekdayAvg
                if (drift >= WEEKEND_BEDTIME_DRIFT_THRESHOLD_MINUTES) {
                    findings += Finding(
                        code = FindingCode.WEEKEND_BEDTIME_DRIFT,
                        severity = Severity.INFO,
                        measured = drift,
                        threshold = WEEKEND_BEDTIME_DRIFT_THRESHOLD_MINUTES,
                        fallbackText = "주말엔 평일보다 평균 대략 ${drift.toInt()}분 정도 늦게 잠드는 편으로 보여요. 주중/주말 취침 " +
                            "시각 차이가 크면 월요일 컨디션에 영향을 줄 수 있어요.",
                    )
                }
            }
        }

        // ── 조언 연속성 ──────────────────────────────────────────
        // 어제 가장 심각했던 문제가 오늘 밤은 어땠는지 짚는다 — 매일 독립된 밤으로만
        // 보지 않고, "어제 권한 방법이 통했는지"까지 이어 붙이는 지점. 새 저장소 없이
        // 이미 저장된 전날 세션을 그때그때 다시 분석해서 비교한다.
        if (totalMinutes > 0) {
            val topYesterdayFinding = yesterdayFindings
                ?.filterNot { it.code == FindingCode.GOOD_NIGHT || it.code == FindingCode.INSUFFICIENT_DATA }
                ?.maxByOrNull { it.severity.ordinal }
            val yesterdayMetric = topYesterdayFinding?.let { todayMetricFor(it.code, data, efficiency, deepRatio * 100) }
            if (topYesterdayFinding != null && yesterdayMetric != null) {
                val (todayValue, higherIsBetter) = yesterdayMetric
                val yesterdayValue = topYesterdayFinding.measured
                val rawDelta = todayValue - yesterdayValue
                val signedDelta = if (higherIsBetter) rawDelta else -rawDelta
                val noiseFloor = FOLLOWUP_NOISE_FLOOR[topYesterdayFinding.code] ?: 0.0

                if (kotlin.math.abs(signedDelta) >= noiseFloor) {
                    val improved = signedDelta > 0
                    findings += Finding(
                        code = if (improved) FindingCode.ADVICE_FOLLOWUP_IMPROVED
                               else FindingCode.ADVICE_FOLLOWUP_NOT_IMPROVED,
                        severity = Severity.INFO,
                        measured = todayValue,
                        threshold = yesterdayValue,
                        baselineValue = yesterdayValue,
                        fallbackText = if (improved) {
                            "어제 짚었던 부분이 오늘 밤 나아졌어요. 지금 하고 있는 방법이 잘 맞는 것 같아요."
                        } else {
                            "어제 짚었던 부분이 오늘 밤도 비슷했어요. 다른 방법을 한번 시도해볼까요?"
                        },
                    )
                }
            }
        }

        // 측정값이 없으면 "지적사항 없음"이 아니라 "판정 불가"다.
        if (findings.isEmpty() && data.sleepMinutes <= 0.0 && totalMinutes <= 0.0) {
            return listOf(
                Finding(
                    code = FindingCode.INSUFFICIENT_DATA,
                    severity = Severity.WARNING,
                    measured = 0.0,
                    threshold = 0.0,
                    fallbackText = "이번 밤은 수면 단계를 분석할 만큼 데이터가 모이지 않았어요. " +
                        "측정을 시작한 뒤 휴대폰을 침대 위에 그대로 두면 더 정확하게 기록됩니다.",
                )
            )
        }

        if (findings.isEmpty()) {
            findings += Finding(
                code = FindingCode.GOOD_NIGHT,
                severity = Severity.INFO,
                measured = efficiency,
                threshold = MIN_SLEEP_EFFICIENCY_PERCENT,
                fallbackText = "특별히 고칠 점이 보이지 않는 밤이었어요. " +
                    "지금의 취침 습관을 그대로 이어가 보세요."
            )
        }

        // 심각한 것부터 보여준다. 화면에 다 담지 못할 때 잘려 나가는 쪽이 덜 중요한 항목이어야 한다.
        val sorted = findings.sortedByDescending { it.severity.ordinal }
        if (!includeComparisonIntro || totalMinutes <= 0) return sorted
        // "내 수면과 비교"가 첫 줄이다(체험 첫 주에도 개인화가 바로 보이게).
        val intro = when {
            recentSampleCount >= MIN_PERSONAL_BASELINE_SAMPLES -> null
            yesterday != null -> compareWithYesterday(data, efficiency, yesterday)
            recentSampleCount == 0 -> Finding(
                code = FindingCode.FIRST_NIGHT_BASELINE,
                severity = Severity.INFO,
                measured = 0.0,
                threshold = 0.0,
                fallbackText = "오늘 밤이 내 수면의 기준선이 돼요. 내일부터는 오늘과 비교해서 무엇이 달라졌는지 알려 드릴게요.",
            )
            else -> null
        }
        return if (intro == null) sorted else listOf(intro) + sorted
    }

    /** 어제와 비교해 변화가 가장 큰 지표 하나를 고른다. 모두 잡음 수준이면 "비슷했어요". */
    private fun compareWithYesterday(
        data: ReportContract.ReportData,
        efficiency: Double,
        yesterday: ReportContract.ReportData,
    ): Finding? {
        val yTotal = yesterday.awakeMinutes + yesterday.lightMinutes + yesterday.deepMinutes + yesterday.remMinutes
        if (yTotal <= 0) return null
        val yEfficiency = yesterday.sleepMinutes / yTotal * 100
        // (지표, 오늘-어제, 클수록 좋은지, 잡음 하한)
        val candidates = listOf(
            Triple(ComparisonMetric.LATENCY, data.sleepLatencyMinutes - yesterday.sleepLatencyMinutes, false) to VS_YESTERDAY_LATENCY_MIN,
            Triple(ComparisonMetric.WAKE_COUNT, (data.wakeCount - yesterday.wakeCount).toDouble(), false) to VS_YESTERDAY_WAKE_MIN,
            Triple(ComparisonMetric.EFFICIENCY, efficiency - yEfficiency, true) to VS_YESTERDAY_EFFICIENCY_MIN,
            Triple(ComparisonMetric.SCORE, (data.sleepScore - yesterday.sleepScore).toDouble(), true) to VS_YESTERDAY_SCORE_MIN,
        )
        val best = candidates
            .filter { (c, floor) -> kotlin.math.abs(c.second) >= floor }
            .maxByOrNull { (c, floor) -> kotlin.math.abs(c.second) / floor }
        val comparison = best?.let { (c, _) ->
            val (metric, delta, higherIsBetter) = c
            Comparison(metric, improved = (delta > 0) == higherIsBetter, delta = kotlin.math.abs(delta).roundToInt())
        } ?: Comparison(metric = null, improved = false, delta = 0)
        return Finding(
            code = FindingCode.YESTERDAY_COMPARISON,
            severity = Severity.INFO,
            measured = comparison.delta.toDouble(),
            threshold = 0.0,
            comparison = comparison,
            fallbackText = "어제와 오늘 밤을 비교했어요.",
        )
    }
}