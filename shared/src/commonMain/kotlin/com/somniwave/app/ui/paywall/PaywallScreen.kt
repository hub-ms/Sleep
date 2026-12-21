package com.somniwave.app.ui.paywall

import com.somniwave.app.resources.early_bird_title
import com.somniwave.app.resources.paywall_regular_price_monthly
import com.somniwave.app.resources.paywall_regular_price_yearly
import com.somniwave.app.resources.paywall_timeline_play_billing_notice
import com.somniwave.app.resources.paywall_feature_self_comparison_title
import com.somniwave.app.resources.paywall_feature_ai_advice_title
import com.somniwave.app.resources.paywall_feature_smart_alarm_title
import com.somniwave.app.ui.theme.display
import com.somniwave.app.resources.paywall_timeline_trial_cancel_note
import com.somniwave.app.resources.paywall_timeline_trial_email_notice
import com.somniwave.app.resources.paywall_feature_wake_cause_title
import com.somniwave.app.resources.ic_alarm
import androidx.compose.ui.graphics.drawscope.Stroke
import com.somniwave.app.resources.logo_moon
import com.somniwave.app.resources.ic_music
import com.somniwave.app.resources.ic_volume_high
import com.somniwave.app.resources.ic_message
import com.somniwave.app.resources.ic_graph
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.todayIn
import com.somniwave.app.resources.paywall_timeline_charge_title
import com.somniwave.app.resources.paywall_timeline_renewal_title
import com.somniwave.app.resources.paywall_timeline_withdrawal
import com.somniwave.app.resources.paywall_timeline_date_label
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.somniwave.app.domain.model.BillingProductDetails
import com.somniwave.app.ui.component.EarlyBirdBanner
import com.somniwave.app.resources.early_bird_guest_desc
import com.somniwave.app.resources.early_bird_member_desc
import com.somniwave.app.resources.early_bird_welcome_desc
import com.somniwave.app.resources.early_bird_welcome_title
import com.somniwave.app.resources.early_bird_expired_title
import com.somniwave.app.resources.early_bird_expired_message
import com.somniwave.app.ui.component.LoadingIndicator
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.ui.component.DialogAction
import com.somniwave.app.ui.component.DialogEmphasis
import com.somniwave.app.resources.paywall_restore_purchases
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.bg_onboarding
import com.somniwave.app.resources.common_close
import com.somniwave.app.resources.common_privacy_policy
import com.somniwave.app.resources.common_terms_of_service
import com.somniwave.app.resources.ic_close
import com.somniwave.app.resources.paywall_cta_founder_monthly
import com.somniwave.app.resources.paywall_cta_start_trial_7day
import com.somniwave.app.resources.paywall_cta_subscribe
import com.somniwave.app.resources.paywall_cycle_monthly
import com.somniwave.app.resources.paywall_cycle_yearly
import com.somniwave.app.resources.paywall_feature_stage_volume_title
import com.somniwave.app.resources.paywall_purchasing
import com.somniwave.app.ui.component.LoadingDialog
import com.somniwave.app.ui.component.SleepNoticeBar
import com.somniwave.app.ui.component.HorizontalTimeline
import com.somniwave.app.ui.component.PillBadge
import com.somniwave.app.ui.component.VerticalTimelineItem
import com.somniwave.app.ui.component.SleepSnackbarKind
import com.somniwave.app.resources.paywall_guest_checkout_link
import com.somniwave.app.resources.paywall_guest_checkout_note
import com.somniwave.app.resources.paywall_guest_checkout_info_title
import com.somniwave.app.resources.paywall_guest_checkout_info_message
import com.somniwave.app.resources.paywall_header_title
import com.somniwave.app.resources.paywall_plan_monthly
import com.somniwave.app.resources.paywall_plan_yearly
import com.somniwave.app.resources.paywall_price_suffix_monthly
import com.somniwave.app.resources.paywall_price_suffix_yearly
import com.somniwave.app.resources.paywall_recommendation
import com.somniwave.app.resources.paywall_savings_percent
import com.somniwave.app.resources.paywall_savings_unit
import com.somniwave.app.resources.paywall_timeline_cancel
import com.somniwave.app.resources.paywall_timeline_charge_today
import com.somniwave.app.resources.paywall_timeline_step1_title
import com.somniwave.app.resources.paywall_timeline_step3_desc_intro
import com.somniwave.app.resources.paywall_timeline_step3_desc_plain
import com.somniwave.app.resources.paywall_timeline_title
import com.somniwave.app.resources.paywall_timeline_today
import com.somniwave.app.resources.paywall_unit_day
import com.somniwave.app.resources.paywall_unit_month
import com.somniwave.app.resources.paywall_unit_year
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import com.somniwave.app.util.BillingPeriod
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import com.somniwave.app.ui.theme.SleepTheme.warning
import com.somniwave.app.resources.paywall_cta_founder_yearly
import com.somniwave.app.resources.paywall_cta_regular_trial_yearly
import com.somniwave.app.resources.paywall_cta_regular_yearly
import com.somniwave.app.resources.paywall_cta_founder_monthly_trial_eligible
import com.somniwave.app.resources.paywall_cta_regular_monthly
import com.somniwave.app.resources.paywall_cta_trial_yearly

/**
 * 플랜 이름은 **결제 주기**로 고른다.
 *
 * 예전에는 productId 로 월간/연간을 갈랐는데, Play 가 내려주는 productId 는 구독 상품
 * ID(`dive_premium`) 하나뿐이라 두 분기 모두 빗나가고 `else -> productId` 가 걸려
 * 화면에 `dive_premium` 이 그대로 찍혔다. 주기는 Play Console 의 base plan ID 철자에
 * 의존하지 않아 더 안전하기도 하다.
 */
/** "1달" / "1년" 처럼 **주기 자체**를 가리키는 말. "월간 플랜" 같은 플랜 이름과는 다르다. */
@Composable
private fun billingCycleLabel(iso: String): String = when (iso.uppercase()) {
    "P1M" -> stringResource(Res.string.paywall_cycle_monthly)
    "P1Y" -> stringResource(Res.string.paywall_cycle_yearly)
    else -> "-"
}

/** 결제 주기(ISO-8601)에 맞는 요금제 이름(월간/연간). */
@Composable
private fun planLabel(billingPeriodIso: String): String = when (billingPeriodIso.uppercase()) {
    "P1M" -> stringResource(Res.string.paywall_plan_monthly)
    "P1Y" -> stringResource(Res.string.paywall_plan_yearly)
    else -> pricePeriodSuffix(billingPeriodIso)
}

/** 가격 뒤에 붙는 주기 표시("/월", "/년"). */
@Composable
private fun pricePeriodSuffix(iso: String): String = when (iso.uppercase()) {
    "P1M" -> stringResource(Res.string.paywall_price_suffix_monthly)
    "P1Y" -> stringResource(Res.string.paywall_price_suffix_yearly)
    else -> ""
}

/**
 * 🎨 UI/UX 개편: "원화기호 대신 글자" — Play가 내려주는 [BillingProductDetails.formattedPrice]는
 * 로케일대로 "₩39,000" 처럼 통화 기호가 붙어 있다. 숫자/쉼표만 남기고 "원"을 직접 붙인다.
 *
 * 원화일 때만 바꾼다. 다른 통화("$9.99")에 같은 처리를 하면 소수점이 사라져 "999원"이 된다.
 */
internal fun splitWonPrice(formattedPrice: String, currencyCode: String): Pair<String, String> =
    if (currencyCode.equals("KRW", ignoreCase = true)) {
        formattedPrice.filter { it.isDigit() || it == ',' } to "원"
    } else {
        formattedPrice to ""
    }

/** [splitWonPrice] 의 두 조각을 이어 붙인 표시 문자열("39,000원"). */
internal fun formatPriceAsWonText(formattedPrice: String, currencyCode: String): String =
    if (currencyCode.equals("KRW", ignoreCase = true)) {
        formattedPrice.filter { it.isDigit() || it == ',' } + "원"
    } else {
        formattedPrice
    }

/** 페이월 화면: 혜택 목록, 요금제 카드, 결제 일정, 구독 버튼, 약관·구매 복원 링크. */
@Composable
fun PaywallContent(
    state: PaywallContract.State,
    onSelectPlan: (String) -> Unit,
    onSubscribeClicked: () -> Unit,
    onDismissError: () -> Unit,
    onNavigateToTerms: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    onBackClick: () -> Unit,
    onRestoreClicked: () -> Unit = {},
    onDismissEarlyBirdExpired: () -> Unit = {},
    /** 가입 직후 띄운 페이월인지. 파운더스 배너가 환영 문구로 바뀐다. */
    fromSignUp: Boolean = false,
) {
    val selectedProduct = state.products.find { it.planId == state.selectedPlanId }
    var showGuestPaymentHelpDialog by remember { mutableStateOf(false) }
    // 연간이 월간 대비 몇 % 싼지. 두 주기가 모두 내려왔을 때만 계산된다.
    val savingsPercent = rememberYearlySavingsPercent(state.products)

    Box(modifier = Modifier.fillMaxSize().background(SleepTheme.background)) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(SleepTheme.background)
            )
        }
        // 결제 진행 중 안내 — 버튼 안 스피너 대신, 조작할 버튼이 없는 대화상자로 보여 준다.
        if (state.isPurchasing) {
            LoadingDialog(message = stringResource(Res.string.paywall_purchasing))
        }
        if (state.earlyBirdExpired) {
            CustomDialog(
                onDismissRequest = onDismissEarlyBirdExpired,
                title = stringResource(Res.string.early_bird_expired_title),
                message = stringResource(Res.string.early_bird_expired_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.common_close),
                    onClick = onDismissEarlyBirdExpired,
                    emphasis = DialogEmphasis.Filled,
                ),
            )
        }
        if (showGuestPaymentHelpDialog) {
            CustomDialog(
                onDismissRequest = { showGuestPaymentHelpDialog = false },
                title = stringResource(Res.string.paywall_guest_checkout_info_title),
                message = stringResource(Res.string.paywall_guest_checkout_info_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.common_close),
                    onClick = { showGuestPaymentHelpDialog = false },
                    emphasis = DialogEmphasis.Filled,
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                // 스크롤되는 내용이 상태바 밑으로 지나가면 시계·아이콘과 글자가 겹친다.
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(Res.string.paywall_header_title),
                    style = MaterialTheme.typography.title,
                    modifier = Modifier.align(Alignment.CenterStart),
                    color = SleepTheme.textPrimary
                )
                IconButton(
                    modifier = Modifier.align(Alignment.TopEnd),
                    onClick = onBackClick
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_close),
                        contentDescription = stringResource(Res.string.common_close),
                        tint = SleepTheme.iconPrimary,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
            }
            // 혜택 일러스트·플랜·타임라인이 남는 높이를 쓰고, CTA 와 약관 링크는 항상 아래에 붙는다.
            // 상단 일러스트와 기능 불렛이 들어가 작은 화면(360x640dp)에서는 넘칠 수 있어 이 영역만 스크롤한다.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 파운더스 특별가 안내는 혜택 목록보다 위. 서버 창(가입 후 1년) 안일 때만 보인다.
                // 가입 직후 처음 뜨는 페이월이면 환영 문구로 바꾼다. 남은 시간은 보여주지 않는다.
                // 게스트·소셜 회원 모두 대상, 지금 구독 중이면 숨긴다(마이페이지와 같은 조건).
                if (state.earlyBird != null && !state.isPremium) {
                    EarlyBirdBanner(
                        title = stringResource(
                            if (fromSignUp) Res.string.early_bird_welcome_title else Res.string.early_bird_title
                        ),
                        description = stringResource(
                            when {
                                fromSignUp -> Res.string.early_bird_welcome_desc
                                state.isGuest -> Res.string.early_bird_guest_desc
                                else -> Res.string.early_bird_member_desc
                            }
                        ),
                    )
                }
                PlanComparison()
                if (state.products.isEmpty() && state.isLoading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().height(72.dp),
                                shape = RoundedCornerShape(16.dp),
                                SleepTheme.surface
                            ) {}
                        }
                    }
                } else {
                    val yearlyProduct = state.products.firstOrNull { it.billingPeriodIso8601.equals("P1Y", true) }
                    val monthlyProduct = state.products.firstOrNull { it.billingPeriodIso8601.equals("P1M", true) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        yearlyProduct?.let { product ->
                            PlanCard(
                                modifier = Modifier.weight(1f),
                                product = product,
                                isSelected = product.planId == state.selectedPlanId,
                                savingsPercent = savingsPercent,
                                founders = state.earlyBird != null,
                                onClick = { onSelectPlan(product.planId) },
                            )
                        }
                        monthlyProduct?.let { product ->
                            PlanCard(
                                modifier = Modifier.weight(1f),
                                product = product,
                                isSelected = product.planId == state.selectedPlanId,
                                savingsPercent = null,
                                founders = state.earlyBird != null,
                                onClick = { onSelectPlan(product.planId) },
                            )
                        }
                    }
                    // 🎨 UI/UX 개편: "타임라인은 플랜 공통" — SubscriptionTimeline은 체험이 없는
                    // 경우도 "오늘 결제" 1단계로 자연스럽게 그려주므로, 연간/월간 구분 없이
                    // 선택된 플랜에 맞춰 항상 안내 타임라인을 보여준다.
                    selectedProduct?.let { SubscriptionTimeline(product = it) }
                }
            }

            // 에러도 다른 화면 스낵바와 같은 모양(경고색 2dp 테두리 + 옅은 안쪽)으로 보여 준다.
            state.errorMessage?.let { message ->
                SleepNoticeBar(
                    message = com.somniwave.app.ui.component.friendlyUserMessage(message),
                    kind = SleepSnackbarKind.Error,
                    actionLabel = stringResource(Res.string.common_close),
                    onAction = onDismissError,
                )
            }

            Button(
                onClick = onSubscribeClicked,
                enabled = !state.isPurchasing && !state.isPremium,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = primary)
            ) {
                run {
                    // 체험이 붙은 상품일 때만 체험 문구를 띄운다. Play 가 체험 offer 를 주지
                    // 않는 경우(이미 써버린 재구독자 등)에는 "구독 시작하기"로 떨어져야 거짓
                    // 약속이 되지 않는다. 실제 체험 기간은 바로 아래 고지문이 Play 가 내려준
                    // 값으로 적으므로, 버튼의 "7일"과 어긋나지 않도록 Play Console 의 체험
                    // 기간을 7일로 맞춰 두어야 한다.
                    //
                    // 연간을 고른 사람에게만 체험 문구를 띄운다. 다만 `hasTrial` 조건은 그대로
                    // 둔다 - Play 가 체험 offer 를 주지 않는 경우(이미 써버린 재구독자 등)에
                    // "7일 무료체험"을 띄우면 거짓 약속이 된다. 체험이 없는 연간은 평소 문구다.
                    val hasTrial = selectedProduct?.freeTrialPeriodIso8601?.isNotBlank() == true
                    val isYearlySelected = selectedProduct?.billingPeriodIso8601.equals("P1Y", ignoreCase = true)
                    val isFounder = state.earlyBird != null
                    val cta = when {
                        isYearlySelected && hasTrial && isFounder -> Res.string.paywall_cta_trial_yearly
                        isYearlySelected && hasTrial -> Res.string.paywall_cta_regular_trial_yearly
                        isYearlySelected && isFounder -> Res.string.paywall_cta_founder_yearly
                        isYearlySelected -> Res.string.paywall_cta_regular_yearly
                        isFounder && hasTrial -> Res.string.paywall_cta_founder_monthly_trial_eligible
                        isFounder -> Res.string.paywall_cta_founder_monthly
                        else -> Res.string.paywall_cta_regular_monthly
                    }
                    Text(
                        text = stringResource(cta),
                        style = MaterialTheme.typography.title,
                        color = SleepTheme.onPrimary,
                    )
                }
            }
            if (state.isGuest) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.paywall_guest_checkout_note),
                        style = MaterialTheme.typography.caption,
                        color = SleepTheme.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(Res.string.paywall_guest_checkout_link),
                        style = MaterialTheme.typography.caption,
                        color = primary,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { showGuestPaymentHelpDialog = true }.padding(4.dp),
                    )
                }
            }
            // 갱신 안내 문구가 여기 있었다. 가격·결제 시점·취소 가능 여부를 위 타임라인이
            // 더 직관적으로 보여주므로 중복이라 걷어냈다. 약관·개인정보 링크는 구독 화면에
            // 있어야 하므로(Play 정책) 남긴다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.common_terms_of_service),
                    style = MaterialTheme.typography.body,
                    textDecoration = TextDecoration.Underline,
                    color = SleepTheme.textSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable { onNavigateToTerms() }
                        .padding(8.dp)
                )
                Text(
                    text = stringResource(Res.string.common_privacy_policy),
                    style = MaterialTheme.typography.body,
                    textDecoration = TextDecoration.Underline,
                    color = SleepTheme.textSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable { onNavigateToPrivacy() }
                        .padding(8.dp)
                )
                Text(
                    text = stringResource(Res.string.paywall_restore_purchases),
                    style = MaterialTheme.typography.body,
                    textDecoration = TextDecoration.Underline,
                    color = SleepTheme.textSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(enabled = !state.isRestoring && !state.isPurchasing) { onRestoreClicked() }
                        .padding(8.dp)
                )
            }
        }
    }
}

/**
 * 페이월 배경.
 *
 * 레포에 있는 전면 배경 에셋은 `bg_onboarding` 하나뿐이라 온보딩과 같은 그림을 쓴다
 * (OnboardingBackground 와 같은 Crop 패턴). 사진 위에 흰 글씨를 얹으면 밝은 영역에서
 * 읽히지 않으므로, CurrentMusicCard 가 쓰는 세로 그라디언트 스크림을 함께 깐다.
 */

/**
 * 연간이 월간보다 몇 % 싼지 계산한다. 두 주기가 모두 내려왔을 때만 값이 나온다.
 *
 * 이 계산은 예전에 있다가 화면 재작성(`b29cdce`) 때 유실됐다. 가격은 Play 가 로캘별로
 * 내려주므로 formattedPrice 가 아니라 priceAmountMicros 로 견줘야 한다.
*/
@Composable
private fun rememberYearlySavingsPercent(products: List<BillingProductDetails>): Int? =
    remember(products) {
        val monthly = products.firstOrNull { it.billingPeriodIso8601.equals("P1M", true) }
        val yearly = products.firstOrNull { it.billingPeriodIso8601.equals("P1Y", true) }
        if (monthly == null || yearly == null) null
        else BillingPeriod.savingsPercent(
            monthlyMicrosPerMonth = monthly.priceAmountMicros,
            yearlyMicrosPerYear = yearly.priceAmountMicros,
        )
    }

/** 요금제 하나의 선택 카드(가격, 추천/할인 뱃지, 월 환산가). */
@Composable
private fun PlanCard(
    product: BillingProductDetails,
    isSelected: Boolean,
    savingsPercent: Int?,
    /** 파운더스 특별가 창 안인지. 배지와 취소선 정가(문자열 리소스)를 함께 보여준다. 결제 가격은 base plan 가격 그대로다. */
    founders: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isYearly = product.billingPeriodIso8601.equals("P1Y", ignoreCase = true)
    val isMonthly = product.billingPeriodIso8601.equals("P1M", ignoreCase = true)
    val regularPrice = when {
        !founders -> null
        isYearly -> stringResource(Res.string.paywall_regular_price_yearly)
        isMonthly -> stringResource(Res.string.paywall_regular_price_monthly)
        else -> null
    }
    val borderColor = if (isSelected) primary else SleepTheme.textTertiary
    Box(modifier = modifier.padding(top = 10.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .selectable(selected = isSelected, onClick = onClick, role = Role.RadioButton)
                .border(2.dp, borderColor, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            color = if (isSelected) primary.copy(alpha = 0.4f) else Color.Transparent
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = planLabel(product.billingPeriodIso8601),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textPrimary,
                    )
                    if (regularPrice != null) {
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = regularPrice,
                            style = MaterialTheme.typography.caption.copy(textDecoration = TextDecoration.LineThrough),
                            color = SleepTheme.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
                val (amount, currencyUnit) = splitWonPrice(product.formattedPrice, product.currencyCode)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = amount,
                        style = MaterialTheme.typography.title,
                        color = SleepTheme.textPrimary,
                    )
                    Text(
                        text = currencyUnit + pricePeriodSuffix(product.billingPeriodIso8601),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                    )
                }
            }
        }
        if (isYearly) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = (-10).dp, x = (-8).dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (savingsPercent != null) {
                    PillBadge(
                        text = stringResource(Res.string.paywall_savings_percent, savingsPercent),
                    )
                }
                PillBadge(
                    text = stringResource(Res.string.paywall_recommendation),
                )
            }
        }
    }
}

/** 페이월이 소개하는 프리미엄 기능 하나(아이콘, 제목). */
private data class PremiumFeature(
    val icon: DrawableResource,
    val title: StringResource,
)

// 차별성이 큰 순서(원인·해석 → 개인화 → 소리). 효능을 단정하는 문구는 쓰지 않는다.
private val premiumFeatures = listOf(
    PremiumFeature(Res.drawable.ic_volume_high, Res.string.paywall_feature_wake_cause_title),
    PremiumFeature(Res.drawable.ic_message, Res.string.paywall_feature_ai_advice_title),
    PremiumFeature(Res.drawable.ic_alarm, Res.string.paywall_feature_smart_alarm_title),
    PremiumFeature(Res.drawable.ic_graph, Res.string.paywall_feature_self_comparison_title),
    PremiumFeature(Res.drawable.ic_volume_high, Res.string.paywall_feature_stage_volume_title),
)

/** 페이월 상단 혜택 캐러셀. 3초마다 다음 혜택으로 가로 이동한다. */
@Composable
private fun PlanComparison() {
    val pagerState = rememberPagerState(pageCount = { premiumFeatures.size })
    LaunchedEffect(pagerState) {
        while (true) {
            delay(3_000)
            pagerState.animateScrollToPage((pagerState.currentPage + 1) % premiumFeatures.size)
        }
    }
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxWidth().height(66.dp),
        pageSpacing = 8.dp,
        contentPadding = PaddingValues(horizontal = 4.dp),
    ) { page ->
        val feature = premiumFeatures[page]
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(SleepTheme.surface, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(SleepTheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(feature.icon),
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(IconSize.Default),
                )
            }
            Text(
                text = stringResource(feature.title).replace("\n", " "),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(premiumFeatures.size) { page ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .width(if (pagerState.currentPage == page) 18.dp else 6.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(if (pagerState.currentPage == page) primary else SleepTheme.textTertiary.copy(alpha = 0.55f))
            )
        }
    }
}

private fun formatNumberWithCommas(value: Long): String =
    value.toString().reversed().chunked(3).joinToString(",").reversed()

/**
 * 무료체험·알림·결제가 **며칠에** 어떻게 진행되는지 보여주는 타임라인. 연간·월간 공통.
 *
 * 단계 라벨은 "N일 차" 대신 실제 날짜(오늘 기준 [SubscriptionSchedule])다. 각 단계 아래 설명 줄은
 * 예전에 만들어 놓고 그리지 않던 값이라 이번에 함께 그린다. 맨 아래에 구독 취소·청약철회 안내를 둔다.
 */
@Composable
private fun SubscriptionTimeline(product: BillingProductDetails) {
    // 체험 기간·할인 조건은 Play 오퍼 데이터에서 만든다(하드코딩하면 Console 설정을 바꿀 때 화면이 틀린다).
    val unitYear = stringResource(Res.string.paywall_unit_year)
    val unitMonth = stringResource(Res.string.paywall_unit_month)
    val unitDay = stringResource(Res.string.paywall_unit_day)

    /** ISO-8601 기간을 "7일" 같은 화면 문구로 바꾼다. */
    fun label(iso: String?): String? = BillingPeriod.toLocalizedLabel(
        iso = iso,
        yearUnit = unitYear,
        monthUnit = unitMonth,
        dayUnit = unitDay,
    )

    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    val schedule = remember(today, product.freeTrialPeriodIso8601, product.billingPeriodIso8601) {
        SubscriptionSchedule.compute(today, product.freeTrialPeriodIso8601, product.billingPeriodIso8601)
    }
    val trialLabel = label(product.freeTrialPeriodIso8601)
    val cycleLabel = billingCycleLabel(product.billingPeriodIso8601)
    val introLabel = label(product.introPeriodIso8601)

    // 할인 단계가 몇 주기인지까지 반영한다(1년 반값이면 P1Y × 1).
    val introSpanLabel = when {
        introLabel == null -> null
        (product.introCycleCount ?: 1) <= 1 -> introLabel
        else -> "$introLabel x ${product.introCycleCount}"
    }

    val chargeDescription = when {
        product.introPriceFormatted != null && introSpanLabel != null ->
            stringResource(
                Res.string.paywall_timeline_step3_desc_intro,
                introSpanLabel,
                formatPriceAsWonText(product.introPriceFormatted, product.currencyCode),
                formatPriceAsWonText(product.formattedPrice, product.currencyCode),
                cycleLabel,
            )

        else -> stringResource(
            Res.string.paywall_timeline_step3_desc_plain,
            formatPriceAsWonText(product.formattedPrice, product.currencyCode),
            cycleLabel,
        )
    }

    val todayLabel = stringResource(Res.string.paywall_timeline_today)
    val trialEnd = schedule.trialEnd
    val hasTrial = trialLabel != null && trialEnd != null
    val steps = buildList {
        if (hasTrial) {
            add(TimelineStepData(todayLabel, stringResource(Res.string.paywall_timeline_step1_title, trialLabel)))
            add(TimelineStepData(monthDayLabel(trialEnd), stringResource(Res.string.paywall_timeline_charge_title)))
            schedule.nextRenewal?.let { renewal ->
                add(TimelineStepData(monthDayLabel(renewal), stringResource(Res.string.paywall_timeline_renewal_title)))
            }
        } else {
            add(TimelineStepData(todayLabel, stringResource(Res.string.paywall_timeline_charge_title)))
            schedule.nextRenewal?.let { renewal ->
                add(TimelineStepData(monthDayLabel(renewal), stringResource(Res.string.paywall_timeline_renewal_title)))
            }
        }
    }
    // 단계 아래 안내: 구독 결제·갱신, Google Play 결제 안내, 구독 관리(해지), 청약철회.
    // 앱이 따로 체험 종료 알림을 보내지 않으므로, Google Play 가 기본 제공하는 결제 안내·구독 관리만 안내한다.
    val notices = buildList {
        if (hasTrial) {
            add(chargeDescription)
        } else {
            add(
                stringResource(
                    Res.string.paywall_timeline_charge_today,
                    formatPriceAsWonText(product.formattedPrice, product.currencyCode),
                    cycleLabel,
                )
            )
        }
        add(stringResource(Res.string.paywall_timeline_play_billing_notice))
        add(stringResource(Res.string.paywall_timeline_cancel))
        if (hasTrial) {
            add(stringResource(Res.string.paywall_timeline_trial_email_notice, trialLabel.orEmpty()))
            add(stringResource(Res.string.paywall_timeline_trial_cancel_note))
        }
        add(stringResource(Res.string.paywall_timeline_withdrawal))
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.paywall_timeline_title),
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary,
            )
            // 가로 타임라인. 원형 노드는 primary 로 통일.
            HorizontalTimeline(
                items = steps.map { step ->
                    VerticalTimelineItem(
                        label = step.label,
                        title = step.title,
                        accent = primary,
                    )
                },
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                notices.forEach { TimelineNotice(it) }
            }
        }
    }
}

/** 타임라인 아래 "· 안내" 한 줄. */
@Composable
private fun TimelineNotice(text: String) {
    Text(
        text = "· $text",
        style = MaterialTheme.typography.caption,
        color = SleepTheme.textSecondary,
    )
}

/** "12월 6일". */
@Composable
private fun monthDayLabel(date: LocalDate): String =
    "${date.year}.${date.month.number.toString().padStart(2, '0')}.${date.day.toString().padStart(2, '0')}"

/** 타임라인 한 단계(시점 라벨, 제목). */
private data class TimelineStepData(
    val label: String,
    val title: String,
)
