package com.soundsleeper.app.ui.paywall

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.model.BillingProductDetails
import com.soundsleeper.app.ui.component.LoadingIndicator
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.bg_onboarding
import com.soundsleeper.app.resources.common_close
import com.soundsleeper.app.resources.common_privacy_policy
import com.soundsleeper.app.resources.common_terms_of_service
import com.soundsleeper.app.resources.ic_alarm
import com.soundsleeper.app.resources.ic_calendar
import com.soundsleeper.app.resources.ic_check
import com.soundsleeper.app.resources.ic_close
import com.soundsleeper.app.resources.ic_premium
import com.soundsleeper.app.resources.paywall_cta_start_trial_7day
import com.soundsleeper.app.resources.paywall_cta_subscribe
import com.soundsleeper.app.resources.paywall_cycle_monthly
import com.soundsleeper.app.resources.paywall_cycle_yearly
import com.soundsleeper.app.resources.paywall_feature_ai_advice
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
import com.soundsleeper.app.resources.paywall_timeline_day_label
import com.soundsleeper.app.resources.paywall_timeline_step1_desc
import com.soundsleeper.app.resources.paywall_timeline_step1_title
import com.soundsleeper.app.resources.paywall_timeline_step2_desc
import com.soundsleeper.app.resources.paywall_timeline_step2_title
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

@Composable
private fun planLabel(billingPeriodIso: String): String = when (billingPeriodIso.uppercase()) {
    "P1M" -> stringResource(Res.string.paywall_plan_monthly)
    "P1Y" -> stringResource(Res.string.paywall_plan_yearly)
    else -> pricePeriodSuffix(billingPeriodIso)
}

@Composable
private fun pricePeriodSuffix(iso: String): String = when (iso.uppercase()) {
    "P1M" -> stringResource(Res.string.paywall_price_suffix_monthly)
    "P1Y" -> stringResource(Res.string.paywall_price_suffix_yearly)
    else -> ""
}

/**
 * 🎨 UI/UX 개편: "원화기호 대신 글자" — Play가 내려주는 [BillingProductDetails.formattedPrice]는
 * 로케일대로 "₩39,000" 처럼 통화 기호가 붙어 있다. 숫자/쉼표만 남기고 "원"을 직접 붙인다.
 */
private fun formatPriceAsWonText(formattedPrice: String): String =
    formattedPrice.filter { it.isDigit() || it == ',' } + "원"

@Composable
fun PaywallContent(
    state: PaywallContract.State,
    onSelectPlan: (String) -> Unit,
    onSubscribeClicked: () -> Unit,
    onDismissError: () -> Unit,
    onNavigateToTerms: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    onBackClick: () -> Unit,
) {
    val selectedProduct = state.products.find { it.planId == state.selectedPlanId }
    // 연간이 월간 대비 몇 % 싼지. 두 주기가 모두 내려왔을 때만 계산된다.
    val savingsPercent = rememberYearlySavingsPercent(state.products)

    Box(modifier = Modifier.fillMaxSize().background(SleepTheme.background)) {
        PaywallBackground()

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
                    style = MaterialTheme.typography.headlineSmall,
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
            // 플랜 카드와 비교표는 이 안에 둔다. 예전에는 루트가 스크롤되지 않아서 큰 시스템
            // 폰트나 영어 문자열에서 아래 내용이 잘려 보이지도 않고 닿을 수도 없었다.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                if (state.isPurchasing) {
                    LoadingIndicator(size = 20.dp, color = onPrimary)
                } else {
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
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            // 갱신 안내 문구가 여기 있었다. 가격·결제 시점·취소 가능 여부를 위 타임라인이
            // 더 직관적으로 보여주므로 중복이라 걷어냈다. 약관·개인정보 링크는 구독 화면에
            // 있어야 하므로(Play 정책) 남긴다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)
            ) {
                Text(
                    text = stringResource(Res.string.common_terms_of_service),
                    style = MaterialTheme.typography.bodyText,
                    textDecoration = TextDecoration.Underline,
                    color = onBackground,
                    modifier = Modifier
                        .clickable { onNavigateToTerms() }
                        .padding(vertical = 4.dp, horizontal = 4.dp)
                )
                Text(
                    text = stringResource(Res.string.common_privacy_policy),
                    style = MaterialTheme.typography.bodyText,
                    textDecoration = TextDecoration.Underline,
                    color = onBackground,
                    modifier = Modifier
                        .clickable { onNavigateToPrivacy() }
                        .padding(vertical = 4.dp, horizontal = 4.dp)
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
                    // 라벨("연간 플랜"/"월간 플랜")은 가격보다 덜 중요한 보조 정보라 캡션
                    // 크기로 줄인다 — 가격 숫자가 더 눈에 띄어야 한다.
                    text = planLabel(product.billingPeriodIso8601),
                    style = MaterialTheme.typography.caption,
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
                            text = formatPriceAsWonText(product.formattedPrice),
                            style = MaterialTheme.typography.sectionTitle,
                            color = primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = pricePeriodSuffix(product.billingPeriodIso8601),
                            style = MaterialTheme.typography.caption,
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

data class PremiumFeatures(
    val icon: DrawableResource,
    val label: StringResource,
)

private val premiumFeatures = listOf(
    PremiumFeatures(Res.drawable.ic_check, Res.string.paywall_feature_premium_music),
    PremiumFeatures(Res.drawable.ic_check, Res.string.paywall_feature_ai_advice),
    PremiumFeatures(Res.drawable.ic_check, Res.string.paywall_feature_self_comparison),
)

/**
 * 🎨 UI/UX 개편: "혜택 목록을 세로로 한 번에" — 하나씩 스와이프해야 보이던 캐러셀 대신,
 * 세 혜택을 전부 한 화면에서 바로 훑어볼 수 있게 세로로 나열한다.
 */
@Composable
private fun PlanComparison() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        onBackground.copy(alpha = 0.05f)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            premiumFeatures.forEach { feature ->
                PremiumFeatureRow(
                    icon = painterResource(feature.icon),
                    label = stringResource(feature.label),
                )
            }
        }
    }
}

@Composable
private fun PremiumFeatureRow(
    icon: Painter,
    label: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = primary,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyHighlight,
            color = onBackground,
        )
    }
}


@Composable
private fun SubscriptionTimeline(product: BillingProductDetails) {
    // 예전에는 세 단계가 전부 하드코딩이었다 — "7일", "5일 차", "7일 차", 그리고 3단계
    // 설명에 "1년 동안 반값"이라고 적혀 있었다. Play Console 에서 체험 기간이나 할인
    // 조건을 바꾸면 화면이 조용히 거짓말을 하게 된다. 단계를 오퍼 데이터에서 만든다.
    val unitYear = stringResource(Res.string.paywall_unit_year)
    val unitMonth = stringResource(Res.string.paywall_unit_month)
    val unitDay = stringResource(Res.string.paywall_unit_day)

    fun label(iso: String?): String? = BillingPeriod.toLocalizedLabel(
        iso = iso,
        yearUnit = unitYear,
        monthUnit = unitMonth,
        dayUnit = unitDay,
    )

    val trialLabel = label(product.freeTrialPeriodIso8601)
    val trialDays = BillingPeriod.approximateDays(product.freeTrialPeriodIso8601)
        .takeIf { it > 0 }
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

    val steps = buildList {
        if (trialLabel != null && trialDays != null) {
            add(
                TimelineStepData(
                    label = stringResource(Res.string.paywall_timeline_today),
                    title = stringResource(Res.string.paywall_timeline_step1_title, trialLabel),
                    description = stringResource(Res.string.paywall_timeline_step1_desc),
                    icon = Res.drawable.ic_calendar,
                )
            )
            // 체험이 알림 리드타임보다 짧으면 보낼 자리가 없다.
            if (trialDays > TRIAL_REMINDER_LEAD_DAYS) {
                add(
                    TimelineStepData(
                        label = stringResource(
                            Res.string.paywall_timeline_day_label,
                            trialDays - TRIAL_REMINDER_LEAD_DAYS,
                        ),
                        title = stringResource(Res.string.paywall_timeline_step2_title),
                        description = stringResource(Res.string.paywall_timeline_step2_desc),
                        isReminder = true,
                        icon = Res.drawable.ic_alarm,
                    )
                )
            }
            add(
                TimelineStepData(
                    label = stringResource(Res.string.paywall_timeline_day_label, trialDays),
                    title = stringResource(Res.string.paywall_timeline_step3_title),
                    description = chargeDescription,
                    icon = Res.drawable.ic_premium,
                )
            )
        } else {
            // 무료체험이 없는 플랜(월간)은 오늘 바로 결제된다. 단계를 세 개로 억지로
            // 맞추면 있지도 않은 체험 기간을 암시하게 된다. 세그먼트가 하나뿐이라 상단
            // 인디케이터 바도 자연히 "즉시 결제" 한 칸으로만 보인다.
            add(
                TimelineStepData(
                    label = stringResource(Res.string.paywall_timeline_today),
                    title = stringResource(Res.string.paywall_timeline_step3_title),
                    description = stringResource(
                        Res.string.paywall_timeline_charge_today,
                        product.formattedPrice,
                        cycleLabel,
                    ),
                    icon = Res.drawable.ic_premium,
                )
            )
        }
    }

    // 오늘이 늘 첫 단계다.
    val currentStepIndex = 0

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.cardFill,
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(Res.string.paywall_timeline_title),
                style = MaterialTheme.typography.bodyText,
                fontWeight = FontWeight.Bold,
                color = onBackground,
            )

            // 1. 상단: 연간/월간에 따라 다른 진행 안내.
            // 🎨 UI/UX 개편: "월간은 텍스트로만, 연간은 트랙 위를 이동하는 원으로" — 월간은
            // 체험 없이 오늘 바로 결제되는 단일 단계라 아이콘·버튼처럼 보이는 상자 없이
            // 아래 상세 텍스트 하나로 충분하다. 연간은 트라이얼→리마인더→결제의 여러 단계가
            // 있어, 화면에 뜰 때 한 번 첫 단계부터 마지막 단계까지 원이 트랙을 따라 이동하며
            // 전체 여정을 보여주는 설명용 애니메이션을 추가한다.
            if (steps.size > 1) {
                TimelineProgressTrack(steps = steps)
            }

            // 2. 하단: 정보 행(Row) 리스트 — 연간/월간 공통. 월간은 단계가 하나뿐이라
            // 사실상 이 텍스트 한 줄이 안내의 전부다.
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                steps.forEachIndexed { index, step ->
                    val isCurrent = index == currentStepIndex

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = step.label,
                            modifier = Modifier.width(54.dp),
                            style = MaterialTheme.typography.caption,
                            fontWeight = FontWeight.Bold,
                            color = if (isCurrent) primary else SleepTheme.textSecondary,
                        )
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.caption,
                            fontWeight = FontWeight.Bold,
                            color = if (isCurrent) primary else onBackground,
                        )
                    }
                }
            }

            // 3. 안내 문구
            Text(
                text = stringResource(Res.string.paywall_timeline_cancel),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
            )
        }
    }
}

/**
 * 구독 안내 타임라인 — 무료체험 시작/종료 알림/구독 시작 각 단계의 아이콘을 그라디언트로
 * 이어진 트랙 위에 한 번에 모두 보여준다.
 *
 * 🎨 UI/UX 개편: "핸들이 움직이는 설명용 애니메이션" 제거 — 전체 여정이 한눈에 다 보이는
 * 쪽이 애니메이션이 끝나기를 기다리는 것보다 빠르게 이해된다. 오늘(0번째 단계)에 해당하는
 * 배지만 강조색으로 채워 지금 위치를 표시한다.
 *
 * 레일 높이·점눈금·배지 모양은 알람 설정 화면의 볼륨 슬라이더/스마트 알람 범위([DialTrack])와
 * 같은 톤으로 맞춘다 — 같은 화면 묶음 안에서 "트랙 위에 값을 표시한다"는 같은 문법을 쓴다.
 */
@Composable
private fun TimelineProgressTrack(steps: List<TimelineStepData>) {
    val dotColor = onPrimary.copy(alpha = 0.4f)
    Box(
        modifier = Modifier.fillMaxWidth().height(TIMELINE_TRACK_HEIGHT),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(TIMELINE_RAIL_HEIGHT)
                .clip(RoundedCornerShape(50.dp))
                .background(
                    Brush.horizontalGradient(colors = listOf(primary, SleepTheme.secondary)),
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = TIMELINE_TRACK_HEIGHT / 2)) {
                val spacing = size.width / steps.size
                for (i in 0..steps.size) {
                    drawCircle(
                        color = dotColor,
                        radius = 1.5.dp.toPx(),
                        center = Offset(i * spacing, size.height / 2),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            steps.forEachIndexed { index, step ->
                val isCurrent = index == 0
                Box(
                    modifier = Modifier
                        .size(TIMELINE_TRACK_HEIGHT)
                        .background(
                            if (isCurrent) primary else SleepTheme.secondary,
                            RoundedCornerShape(16.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(step.icon),
                        contentDescription = step.label,
                        tint = onPrimary,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
            }
        }
    }
}

/** 단계 배지(원) 크기 — [DialTrack]의 핸들 크기(32dp)와 맞춘다. */
private val TIMELINE_TRACK_HEIGHT = 32.dp

/** 배지 사이를 잇는 레일 높이 — [DialTrack]의 트랙 높이(24dp)와 맞춘다. */
private val TIMELINE_RAIL_HEIGHT = 24.dp

/** 무료체험이 끝나기 며칠 전에 알림을 보내는지. */
private const val TRIAL_REMINDER_LEAD_DAYS = 2

private data class TimelineStepData(
    val label: String,
    val title: String,
    val description: String,
    // 체험 종료를 미리 알려주는 단계에만 알림 아이콘을 붙이기 위한 표시.
    val isReminder: Boolean = false,
    // 🎨 UI/UX 개편: 상태 인디케이터 바의 각 세그먼트에 줄글 대신 숫자+아이콘을 보여주기
    // 위해 추가했다. 단계 의미(오늘 시작/리마인더/결제)에 맞는 아이콘을 각 생성부에서 정한다.
    val icon: DrawableResource,
)
