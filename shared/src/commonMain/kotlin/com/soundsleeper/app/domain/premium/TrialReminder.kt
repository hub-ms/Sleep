package com.soundsleeper.app.domain.premium

import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.domain.model.SubscriptionStatus
import com.soundsleeper.app.platform.TrialReminderScheduler
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** 체험 종료 몇 ms 전에 알릴지 — 페이월 타임라인의 "무료체험 종료 2일 전 알림" 약속. */
const val TRIAL_REMINDER_LEAD_MILLIS: Long = 2L * 24 * 60 * 60 * 1000

/** 체험 종료 추정 시각보다 서버 만료 시각이 이만큼 넘게 뒤면 이미 유료로 전환된 것으로 본다. */
private const val TRIAL_END_SLACK_MILLIS: Long = 24L * 60 * 60 * 1000

/** [decideTrialReminder]의 결과. */
sealed interface TrialReminderDecision {
    /** [atMillis]에 예약한다. */
    data class Schedule(val atMillis: Long) : TrialReminderDecision
    /** 예약을 취소하고 체험 기록을 지운다(해지·만료·유료 전환). */
    data object Clear : TrialReminderDecision
    /** 체험 기록은 두되 지금은 예약하지 않는다(알릴 시각이 이미 지남). */
    data object Skip : TrialReminderDecision
}

/**
 * 서버가 내려준 구독 상태로 체험 종료 안내를 어떻게 할지 정하는 순수 로직.
 *
 * @param trialEndEstimateMillis 체험으로 구매했을 때 기록한 종료 추정 시각(구매 시각 + 체험 일수).
 * 체험 구매 기록이 없으면 null — 이때는 아무것도 하지 않는다(Skip).
 */
fun decideTrialReminder(
    nowMillis: Long,
    trialEndEstimateMillis: Long?,
    status: SubscriptionStatus,
): TrialReminderDecision {
    if (trialEndEstimateMillis == null) return TrialReminderDecision.Skip
    // 해지했거나(자동 갱신 꺼짐) 구독이 없으면 결제될 일이 없으니 알릴 것도 없다.
    if (!status.isPremium || !status.willRenew) return TrialReminderDecision.Clear
    // 체험 중에는 서버 만료 시각 = 체험 종료 시각. 그보다 한참 뒤면 이미 유료로 넘어간 것.
    val end = status.expiryTimeMillis ?: trialEndEstimateMillis
    if (end > trialEndEstimateMillis + TRIAL_END_SLACK_MILLIS) return TrialReminderDecision.Clear
    if (end <= nowMillis) return TrialReminderDecision.Clear
    val at = end - TRIAL_REMINDER_LEAD_MILLIS
    return if (at > nowMillis) TrialReminderDecision.Schedule(at) else TrialReminderDecision.Skip
}

/**
 * 체험 구매를 기록하고, 구독 상태가 새로 올 때마다 [decideTrialReminder]대로 알림 예약을 맞춘다.
 * 서버에는 체험 여부 필드가 없어서, 이 기기에서 체험 오퍼로 결제했을 때만 알린다.
 */
@OptIn(ExperimentalTime::class)
class TrialReminderCoordinator(
    private val settings: ObservableSettings,
    private val scheduler: TrialReminderScheduler,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    /** 체험 오퍼로 결제를 시작했을 때 부른다(검증 응답이 오기 전에). */
    fun markTrialPurchase(trialDays: Int) {
        if (trialDays <= 0) return
        settings.putLong(KEY_TRIAL_END_ESTIMATE, now() + trialDays * 24L * 60 * 60 * 1000)
    }

    /** 구독 상태(검증·복원·조회 결과)를 받을 때마다 부른다. */
    fun onSubscriptionStatus(status: SubscriptionStatus) {
        val estimate = settings.getLongOrNull(KEY_TRIAL_END_ESTIMATE)
        when (val decision = decideTrialReminder(now(), estimate, status)) {
            is TrialReminderDecision.Schedule -> scheduler.schedule(decision.atMillis)
            TrialReminderDecision.Clear -> {
                scheduler.cancel()
                settings.remove(KEY_TRIAL_END_ESTIMATE)
            }
            TrialReminderDecision.Skip -> Unit
        }
    }

    companion object {
        const val KEY_TRIAL_END_ESTIMATE = "trial_end_estimate_millis"
    }
}
