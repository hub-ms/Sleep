package com.soundsleeper.app.ui.paywall

import com.soundsleeper.app.resources.paywall_timeline_play_reminder_notice
import com.soundsleeper.app.resources.paywall_feature_self_comparison_title
import com.soundsleeper.app.resources.paywall_feature_ai_advice_title
import com.soundsleeper.app.resources.paywall_feature_smart_alarm_title
import com.soundsleeper.app.resources.paywall_feature_smart_alarm
import com.soundsleeper.app.resources.paywall_feature_wake_cause_title
import com.soundsleeper.app.resources.paywall_feature_wake_cause
import com.soundsleeper.app.resources.ic_alarm
import com.soundsleeper.app.resources.paywall_feature_premium_music_title
import com.soundsleeper.app.resources.chopin_nocturne
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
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
import com.soundsleeper.app.resources.paywall_timeline_charge_title
import com.soundsleeper.app.resources.paywall_timeline_renewal_title
import com.soundsleeper.app.resources.paywall_timeline_withdrawal
import com.soundsleeper.app.resources.paywall_timeline_date_label
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.model.BillingProductDetails
import com.soundsleeper.app.ui.component.EarlyBirdBanner
import com.soundsleeper.app.ui.component.LoadingIndicator
import com.soundsleeper.app.resources.paywall_restore_purchases
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.bg_onboarding
import com.soundsleeper.app.resources.common_close
import com.soundsleeper.app.resources.common_privacy_policy
import com.soundsleeper.app.resources.common_terms_of_service
import com.soundsleeper.app.resources.ic_close
import com.soundsleeper.app.resources.paywall_cta_start_trial_7day
import com.soundsleeper.app.resources.paywall_cta_subscribe
import com.soundsleeper.app.resources.paywall_cycle_monthly
import com.soundsleeper.app.resources.paywall_cycle_yearly
import com.soundsleeper.app.resources.paywall_feature_ai_advice
import com.soundsleeper.app.resources.paywall_purchasing
import com.soundsleeper.app.ui.component.LoadingDialog
import com.soundsleeper.app.resources.paywall_feature_premium_music
import com.soundsleeper.app.resources.paywall_feature_self_comparison
import com.soundsleeper.app.resources.paywall_header_title
import com.soundsleeper.app.resources.paywall_plan_monthly
import com.soundsleeper.app.resources.paywall_plan_yearly
import com.soundsleeper.app.resources.paywall_price_suffix_monthly
import com.soundsleeper.app.resources.paywall_price_suffix_yearly
import com.soundsleeper.app.resources.paywall_savings_percent
import com.soundsleeper.app.resources.paywall_timeline_cancel
import com.soundsleeper.app.resources.paywall_timeline_charge_today
import com.soundsleeper.app.resources.paywall_timeline_step1_title
import com.soundsleeper.app.resources.paywall_timeline_step3_desc_intro
import com.soundsleeper.app.resources.paywall_timeline_step3_desc_plain
import com.soundsleeper.app.resources.paywall_timeline_step3_title
import com.soundsleeper.app.resources.paywall_timeline_title
import com.soundsleeper.app.resources.paywall_timeline_today
import com.soundsleeper.app.resources.paywall_unit_day
import com.soundsleeper.app.resources.paywall_unit_month
import com.soundsleeper.app.resources.paywall_unit_year
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.bodyHighlight
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import com.soundsleeper.app.util.BillingPeriod
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.onPrimary
import com.soundsleeper.app.ui.theme.SleepTheme.warning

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
) {
    val selectedProduct = state.products.find { it.planId == state.selectedPlanId }
    // 연간이 월간 대비 몇 % 싼지. 두 주기가 모두 내려왔을 때만 계산된다.
    val savingsPercent = rememberYearlySavingsPercent(state.products)

    Box(modifier = Modifier.fillMaxSize().background(SleepTheme.background)) {
        PaywallBackground()
        // 결제 진행 중 안내 — 버튼 안 스피너 대신, 조작할 버튼이 없는 대화상자로 보여 준다.
        if (state.isPurchasing) {
            LoadingDialog(message = stringResource(Res.string.paywall_purchasing))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                // 스크롤되는 내용이 상태바 밑으로 지나가면 시계·아이콘과 글자가 겹친다.
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(Res.string.paywall_header_title),
                    style = MaterialTheme.typography.sectionTitle,
                    modifier = Modifier.align(Alignment.CenterStart),
                    fontWeight = FontWeight.Bold,
                    color = onBackground
                )
                IconButton(
                    modifier = Modifier.align(Alignment.TopEnd),
                    onClick = onBackClick
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_close),
                        contentDescription = stringResource(Res.string.common_close),
                        tint = onBackground,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
            }
            // 페이월은 스크롤 없이 한 화면에 모두 보여준다(작은 화면 360x640dp 기준으로 간격을 맞췄다).
            // 혜택·플랜·타임라인이 남는 높이를 쓰고, CTA 와 약관 링크는 항상 아래에 붙는다.
            Column(
                modifier = Modifier
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 얼리버드 안내는 혜택 목록보다 위 — 가격 결정 전에 "지금 요금이 유지된다"를
                // 먼저 보여주는 편이 결제·가입을 미루는 이유를 줄인다.
                state.earlyBird?.let { EarlyBirdBanner(status = it) }
                PlanComparison()
                if (state.products.isEmpty() && state.isLoading) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(2) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().height(72.dp),
                                shape = RoundedCornerShape(16.dp),
                                onBackground.copy(alpha = 0.05f)
                            ) {}
                        }
                    }
                } else {
                    // 🎨 UI/UX 개편: "플랜 카드를 세로 스택으로" — 가로로 나란히 두면 카드
                    // 하나의 폭이 좁아져 가격·추천 라벨이 붙어 보였다. 세로로 쌓아 각 카드가
                    // 전체 폭을 쓰게 한다.
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.products.forEach { product ->
                            val isYearly = product.billingPeriodIso8601.equals("P1Y", ignoreCase = true)
                            PlanCard(
                                modifier = Modifier.fillMaxWidth(),
                                product = product,
                                isSelected = product.planId == state.selectedPlanId,
                                savingsPercent = savingsPercent.takeIf { isYearly },
                                onClick = { onSelectPlan(product.planId) }
                            )
                        }
                    }
                    // 🎨 UI/UX 개편: "타임라인은 플랜 공통" — SubscriptionTimeline은 체험이 없는
                    // 경우도 "오늘 결제" 1단계로 자연스럽게 그려주므로, 연간/월간 구분 없이
                    // 선택된 플랜에 맞춰 항상 안내 타임라인을 보여준다.
                    selectedProduct?.let { SubscriptionTimeline(product = it) }
                }
            }

            state.errorMessage?.let { message ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = warning.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = message,
                            color = warning,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissError, modifier = Modifier.size(32.dp)) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_close),
                                contentDescription = stringResource(Res.string.common_close),
                                tint = warning,
                                modifier = Modifier.size(IconSize.Default)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onSubscribeClicked,
                enabled = !state.isPurchasing && !state.isPremium,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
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
                    val hasTrial = selectedProduct
                        ?.let { BillingPeriod.toLocalizedLabel(it.freeTrialPeriodIso8601) } != null
                    val isYearlySelected =
                        selectedProduct?.billingPeriodIso8601.equals("P1Y", ignoreCase = true)
                    Text(
                        text = when {
                            isYearlySelected && hasTrial ->
                                stringResource(Res.string.paywall_cta_start_trial_7day)

                            else -> stringResource(Res.string.paywall_cta_subscribe)
                        },
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.sectionTitle
                    )
                }
            }
            // 갱신 안내 문구가 여기 있었다. 가격·결제 시점·취소 가능 여부를 위 타임라인이
            // 더 직관적으로 보여주므로 중복이라 걷어냈다. 약관·개인정보 링크는 구독 화면에
            // 있어야 하므로(Play 정책) 남긴다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.common_terms_of_service),
                    style = MaterialTheme.typography.caption,
                    textDecoration = TextDecoration.Underline,
                    color = onBackground.copy(alpha = 0.8f),
                    maxLines = 1,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable { onNavigateToTerms() }
                        .padding(horizontal = 8.dp, vertical = 14.dp)
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.caption,
                    color = onBackground.copy(alpha = 0.5f),
                )
                Text(
                    text = stringResource(Res.string.common_privacy_policy),
                    style = MaterialTheme.typography.caption,
                    textDecoration = TextDecoration.Underline,
                    color = onBackground.copy(alpha = 0.8f),
                    maxLines = 1,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable { onNavigateToPrivacy() }
                        .padding(horizontal = 8.dp, vertical = 14.dp)
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.caption,
                    color = onBackground.copy(alpha = 0.5f),
                )
                Text(
                    text = stringResource(Res.string.paywall_restore_purchases),
                    style = MaterialTheme.typography.caption,
                    textDecoration = TextDecoration.Underline,
                    color = onBackground.copy(alpha = 0.8f),
                    maxLines = 1,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(enabled = !state.isRestoring && !state.isPurchasing) { onRestoreClicked() }
                        .padding(horizontal = 8.dp, vertical = 14.dp)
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
@Composable
private fun PaywallBackground() {
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(Res.drawable.bg_onboarding),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.55f),
                            Color.Black.copy(alpha = 0.85f),
                        )
                    )
                )
        )
    }
}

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

/** 추천 뱃지가 있는 카드의 라벨+가격 칸 높이에 맞춘 공통 최소 높이. */
private val PLAN_CARD_PRICE_COLUMN_HEIGHT = 56.dp

/** 요금제 하나의 선택 카드(가격, 할인율 배지). */
@Composable
private fun PlanCard(
    product: BillingProductDetails,
    isSelected: Boolean,
    savingsPercent: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isSelected) primary else onBackground.copy(0.4f)
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = isSelected, onClick = onClick, role = Role.RadioButton)
                .border(2.dp,borderColor, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent
        ) {
            // 🎨 UI/UX 개편: "가격/할인율을 추천 뱃지 아래로" — 전에는 플랜 라벨+가격이
            // 카드 가운데 한 덩어리로 쌓여 있고 "추천" 뱃지는 별개로 우측 상단에 떠 있었다.
            // 라벨은 왼쪽, 가격·주기·할인율은 오른쪽에 뱃지와 같은 세로줄로 묶는다 —
            // 뱃지가 있는 카드는 그 묶음이 뱃지 바로 아래에서 시작하도록 띄운다.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = planLabel(product.billingPeriodIso8601),
                    style = MaterialTheme.typography.sectionTitle,
                    color = onBackground,
                    fontWeight = FontWeight.Bold
                )
                Column(
                    horizontalAlignment = Alignment.End,
                    // 🎨 UI/UX 개편: "연간/월간 카드 높이 통일" — 추천 뱃지가 있는 연간 카드만
                    // 위쪽에 28dp를 더 띄워 뱃지 자리를 만들던 조건부 padding을 없앤다. 대신
                    // 두 카드 모두 이 칸에 같은 최소 높이를 주고 내용을 가운데로 모아서, 뱃지가
                    // 있어도 없어도 카드 내용 영역 높이가 똑같다.
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    modifier = Modifier.heightIn(min = PLAN_CARD_PRICE_COLUMN_HEIGHT),
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = formatPriceAsWonText(product.formattedPrice, product.currencyCode),
                            style = MaterialTheme.typography.sectionTitle,
                            color = primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = pricePeriodSuffix(product.billingPeriodIso8601),
                            style = MaterialTheme.typography.bodyText,
                            color = onBackground.copy(alpha = 0.7f),
                            modifier = Modifier.padding(start = 2.dp)
                        )
                    }
                    if (savingsPercent != null) {
                        Text(
                            text = stringResource(Res.string.paywall_savings_percent, savingsPercent),
                            style = MaterialTheme.typography.caption,
                            color = warning,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

/** 캐러셀 카드 한 장의 그림 종류. 기능 전용 일러스트가 없어 앱에 있는 에셋으로 그린다. */
private enum class FeatureArt { SMART_ALARM, MUSIC, WAKE_CAUSE, ADVICE, TREND }

/** 페이월 캐러셀의 프리미엄 혜택 하나(그림, 제목, 한 줄 설명). */
private data class PremiumFeature(
    val art: FeatureArt,
    val title: StringResource,
    val description: StringResource,
)

// 출시 빌드에 실제로 켜져 있는 프리미엄 기능만 내세운다(뇌파·사운드 믹스는 출시 범위에서 꺼져 있다).
private val premiumFeatures = listOf(
    PremiumFeature(FeatureArt.SMART_ALARM, Res.string.paywall_feature_smart_alarm_title, Res.string.paywall_feature_smart_alarm),
    PremiumFeature(FeatureArt.MUSIC, Res.string.paywall_feature_premium_music_title, Res.string.paywall_feature_premium_music),
    PremiumFeature(FeatureArt.WAKE_CAUSE, Res.string.paywall_feature_wake_cause_title, Res.string.paywall_feature_wake_cause),
    PremiumFeature(FeatureArt.ADVICE, Res.string.paywall_feature_ai_advice_title, Res.string.paywall_feature_ai_advice),
    PremiumFeature(FeatureArt.TREND, Res.string.paywall_feature_self_comparison_title, Res.string.paywall_feature_self_comparison),
)

/**
 * 프리미엄 혜택 캐러셀 — 가로로 넘기는 카드(그림 + 제목 + 한 줄 설명)와 아래 페이지 점.
 *
 * 예전에는 체크 아이콘 + 문장 다섯 줄을 세로로 늘어놓아, 글자만 많고 무엇을 받는지 한눈에 들어오지 않았다.
 * 다음 카드가 오른쪽에 살짝 보이게 해서 넘길 수 있다는 걸 알린다.
 */
@Composable
private fun PlanComparison() {
    val shown = premiumFeatures
    val pagerState = rememberPagerState(pageCount = { shown.size })
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(end = 40.dp),
            pageSpacing = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            FeatureCard(shown[page])
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(shown.size) { i ->
                val selected = pagerState.currentPage == i
                Box(
                    modifier = Modifier
                        .size(width = if (selected) 16.dp else 6.dp, height = 6.dp)
                        .background(
                            if (selected) primary else onBackground.copy(alpha = 0.3f),
                            CircleShape,
                        )
                )
            }
        }
    }
}

/** 캐러셀 카드 한 장. */
@Composable
private fun FeatureCard(feature: PremiumFeature) {
    Surface(
        modifier = Modifier.fillMaxWidth().height(FEATURE_CARD_HEIGHT),
        shape = RoundedCornerShape(16.dp),
        color = onBackground.copy(alpha = 0.06f),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FeatureIllustration(feature.art, Modifier.size(FEATURE_ART_SIZE))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(feature.title),
                    style = MaterialTheme.typography.bodyHighlight,
                    fontWeight = FontWeight.Bold,
                    color = onBackground,
                )
                Text(
                    text = stringResource(feature.description),
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                )
            }
        }
    }
}

/** 기능별 그림. 곡 커버·로고 에셋과 간단한 Canvas 로 구성한다. */
@Composable
private fun FeatureIllustration(art: FeatureArt, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    when (art) {
        FeatureArt.MUSIC -> Image(
            painter = painterResource(Res.drawable.chopin_nocturne),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )

        FeatureArt.SMART_ALARM -> Box(
            modifier = modifier.clip(shape).background(primary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_alarm),
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(44.dp),
            )
        }

        FeatureArt.WAKE_CAUSE -> WakeCauseArt(modifier = modifier.clip(shape).background(primary.copy(alpha = 0.12f)))

        FeatureArt.ADVICE, FeatureArt.TREND -> MiniTrendArt(
            comparison = art == FeatureArt.TREND,
            modifier = modifier.clip(shape).background(primary.copy(alpha = 0.12f)),
        )
    }
}

/** 밤사이 수면 깊이 막대 중 하나가 튀어 오른 지점에 경고 점을 찍은 그림(깬 원인 분석). */
@Composable
private fun WakeCauseArt(modifier: Modifier) {
    val bar = primary.copy(alpha = 0.55f)
    val alert = SleepTheme.warning
    Canvas(modifier = modifier.padding(14.dp)) {
        val heights = listOf(0.35f, 0.6f, 0.8f, 0.15f, 0.7f, 0.5f)
        val gap = size.width * 0.06f
        val barW = (size.width - gap * (heights.size - 1)) / heights.size
        heights.forEachIndexed { i, h ->
            val isWake = i == 3
            val x = i * (barW + gap)
            // 깊을수록 아래로 긴 막대. 깬 순간(i=3)은 짧고 경고색이다.
            drawRoundRect(
                color = if (isWake) alert else bar,
                topLeft = Offset(x, size.height * 0.3f),
                size = Size(barW, size.height * 0.7f * h),
                cornerRadius = CornerRadius(barW / 2f),
            )
            if (isWake) {
                drawCircle(alert, radius = barW * 0.45f, center = Offset(x + barW / 2f, size.height * 0.14f))
            }
        }
    }
}

/** 작은 꺾은선(조언) 또는 지난 기간 대비 막대 두 개(비교) 그림. */
@Composable
private fun MiniTrendArt(comparison: Boolean, modifier: Modifier) {
    val line = primary
    val faded = onBackground.copy(alpha = 0.3f)
    Canvas(modifier = modifier.padding(14.dp)) {
        if (comparison) {
            val barW = size.width / 5f
            listOf(0.45f to faded, 0.8f to line).forEachIndexed { i, (h, c) ->
                val x = size.width * (0.25f + i * 0.35f) - barW / 2f
                drawRoundRect(
                    color = c,
                    topLeft = Offset(x, size.height * (1f - h)),
                    size = Size(barW, size.height * h),
                    cornerRadius = CornerRadius(barW / 2f),
                )
            }
        } else {
            val ys = listOf(0.7f, 0.55f, 0.65f, 0.35f, 0.2f)
            val step = size.width / (ys.size - 1)
            val path = Path()
            ys.forEachIndexed { i, y ->
                val p = Offset(i * step, size.height * y)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, line, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
            ys.forEachIndexed { i, y -> drawCircle(line, radius = 4.dp.toPx(), center = Offset(i * step, size.height * y)) }
        }
    }
}

private val FEATURE_CARD_HEIGHT = 112.dp
private val FEATURE_ART_SIZE = 88.dp

/**
 * 무료체험·알림·결제가 **며칠에** 어떻게 진행되는지 보여주는 타임라인. 연간·월간 공통.
 *
 * 단계 라벨은 "N일 차" 대신 실제 날짜(오늘 기준 [SubscriptionSchedule])다. 각 단계 아래 설명 줄은
 * 예전에 만들어 놓고 그리지 않던 값이라 이번에 함께 그린다. 맨 아래에 구독 취소·청약철회 안내를 둔다.
 */
@OptIn(ExperimentalTime::class)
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
                product.introPriceFormatted,
                product.formattedPrice,
                cycleLabel,
            )

        else -> stringResource(
            Res.string.paywall_timeline_step3_desc_plain,
            product.formattedPrice,
            cycleLabel,
        )
    }

    val todayLabel = stringResource(Res.string.paywall_timeline_today)
    val trialEnd = schedule.trialEnd
    val hasTrial = trialLabel != null && trialEnd != null
    val steps = buildList {
        if (hasTrial) {
            add(TimelineStepData(todayLabel, stringResource(Res.string.paywall_timeline_step1_title, trialLabel!!)))
            add(TimelineStepData(monthDayLabel(trialEnd!!), stringResource(Res.string.paywall_timeline_step3_title)))
        } else {
            // 무료체험이 없으면 오늘 바로 결제되고, 다음 갱신일을 보여준다.
            add(TimelineStepData(todayLabel, stringResource(Res.string.paywall_timeline_charge_title)))
            schedule.nextRenewal?.let { renewal ->
                add(TimelineStepData(monthDayLabel(renewal), stringResource(Res.string.paywall_timeline_renewal_title)))
            }
        }
    }
    // 단계 아래 안내: 체험 종료 알림, 구독 갱신, 해지, 청약철회.
    val notices = buildList {
        if (hasTrial) {
            // 체험 종료 안내는 Google Play 가 직접 보내는 알림에 맡긴다.
            add(stringResource(Res.string.paywall_timeline_play_reminder_notice))
            add(chargeDescription)
        } else {
            add(
                stringResource(
                    Res.string.paywall_timeline_charge_today,
                    product.formattedPrice,
                    cycleLabel,
                )
            )
        }
        add(stringResource(Res.string.paywall_timeline_cancel))
        add(stringResource(Res.string.paywall_timeline_withdrawal))
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.cardFill,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.paywall_timeline_title),
                style = MaterialTheme.typography.bodyText,
                fontWeight = FontWeight.Bold,
                color = onBackground,
            )
            // 왼쪽에서 오른쪽으로 흐르는 가로 타임라인. 오늘 단계만 primary 로 강조한다.
            HorizontalTimeline(steps = steps)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                notices.forEach { TimelineNotice(it) }
            }
        }
    }
}

/**
 * 구독 일정 가로 타임라인. 단계마다 같은 폭의 열(날짜 → 점 → 제목)을 두고, 점들을 가로선으로 잇는다.
 * 각 열이 자기 절반씩 선을 그려서 열 폭이 같으면 선이 끊기지 않는다.
 */
@Composable
private fun HorizontalTimeline(steps: List<TimelineStepData>) {
    val lineColor = onBackground.copy(alpha = 0.18f)
    Row(modifier = Modifier.fillMaxWidth()) {
        steps.forEachIndexed { index, step ->
            val accent = if (index == 0) primary else SleepTheme.secondary
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = step.label,
                    style = MaterialTheme.typography.caption,
                    fontWeight = FontWeight.Bold,
                    color = SleepTheme.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                Canvas(modifier = Modifier.fillMaxWidth().height(TIMELINE_DOT_SIZE)) {
                    val cy = size.height / 2f
                    val cx = size.width / 2f
                    val stroke = TIMELINE_LINE_WIDTH.toPx()
                    if (index > 0) drawLine(lineColor, Offset(0f, cy), Offset(cx, cy), stroke)
                    if (index < steps.lastIndex) drawLine(lineColor, Offset(cx, cy), Offset(size.width, cy), stroke)
                    drawCircle(accent, radius = size.height / 2f, center = Offset(cx, cy))
                }
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.caption,
                    color = onBackground,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

private val TIMELINE_DOT_SIZE = 12.dp
private val TIMELINE_LINE_WIDTH = 2.dp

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
    stringResource(Res.string.paywall_timeline_date_label, date.month.number, date.day)

/** 타임라인 한 단계(시점 라벨, 제목). */
private data class TimelineStepData(
    val label: String,
    val title: String,
)

