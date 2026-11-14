package com.soundsleeper.app.ui.onboarding

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.platform.PlatformBackHandler
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.common_next
import com.soundsleeper.app.resources.common_done
import com.soundsleeper.app.resources.onboarding_skip
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.resources.survey_opt_6_7h
import com.soundsleeper.app.resources.survey_opt_7_8h
import com.soundsleeper.app.resources.survey_opt_deeper_sleep
import com.soundsleeper.app.resources.survey_opt_faster_sleep_onset
import com.soundsleeper.app.resources.survey_opt_frequent_waking
import com.soundsleeper.app.resources.survey_opt_over_8h
import com.soundsleeper.app.resources.survey_opt_reduce_snoring_goal
import com.soundsleeper.app.resources.survey_opt_refreshed_waking
import com.soundsleeper.app.resources.survey_opt_sleep_latency
import com.soundsleeper.app.resources.survey_opt_snoring
import com.soundsleeper.app.resources.survey_opt_tired_on_waking
import com.soundsleeper.app.resources.survey_opt_under_6h
import com.soundsleeper.app.resources.survey_q1_description
import com.soundsleeper.app.resources.survey_q1_title
import com.soundsleeper.app.resources.survey_q2_description
import com.soundsleeper.app.resources.survey_q2_title
import com.soundsleeper.app.resources.survey_q3_description
import com.soundsleeper.app.resources.survey_q3_title
import com.soundsleeper.app.ui.component.SelectableCard
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.launch
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground

/**
 * 온보딩 설문 한 문항.
 *
 * 가입 전에 사용자가 자기 문제를 한 번 말하게 해 이어지는 화면들이 남 얘기처럼 느껴지지
 * 않게 하는 것이 목적이다. 답은 로컬에 저장만 하고 지금은 읽어서 쓰는 곳이 없다
 * (추천·기본값 설정에 나중에 쓸 수 있다).
 */
/** 선택지 한 칸. [key] 는 저장·비교에 쓰는 안정적인 식별자이고, [labelRes] 는 화면에 뭐라고
 * 적을지다. 예전에는 화면에 그려지는 한국어 문장 그 자체가 저장값이자 비교값이었다 —
 * 언어가 바뀌면 이미 고른 답이 더는 "같은 답"으로 인식되지 않는, HomeTab 과 같은 종류의
 * 버그였다. */
data class SurveyOption(
    val key: String,
    val labelRes: StringResource,
)

data class SurveyQuestion(
    val key: String,
    val titleRes: StringResource,
    val descriptionRes: StringResource,
    val options: List<SurveyOption>,
    /** 여러 개를 고를 수 있는 문항인지. 불편한 점은 보통 하나가 아니다. */
    val allowMultiple: Boolean = false,
    /** 다음으로 넘어가는 데 필요한 최소 선택 수. */
    val minSelection: Int = 1,
)

val onboardingSurveyQuestions = listOf(
    SurveyQuestion(
        key = "sleep_concern",
        titleRes = Res.string.survey_q1_title,
        // 불편한 점은 보통 한 가지가 아니다. 하나만 고르게 하면 나머지는 없는 일이 된다.
        descriptionRes = Res.string.survey_q1_description,
        options = listOf(
            SurveyOption("sleep_latency", Res.string.survey_opt_sleep_latency),
            SurveyOption("frequent_waking", Res.string.survey_opt_frequent_waking),
            SurveyOption("tired_on_waking", Res.string.survey_opt_tired_on_waking),
            SurveyOption("snoring", Res.string.survey_opt_snoring),
        ),
        allowMultiple = true,
    ),
    SurveyQuestion(
        key = "sleep_goal",
        titleRes = Res.string.survey_q2_title,
        descriptionRes = Res.string.survey_q2_description,
        options = listOf(
            SurveyOption("under_6h", Res.string.survey_opt_under_6h),
            SurveyOption("6_7h", Res.string.survey_opt_6_7h),
            SurveyOption("7_8h", Res.string.survey_opt_7_8h),
            SurveyOption("over_8h", Res.string.survey_opt_over_8h),
        ),
    ),
    // 3번째 문항. 앞의 두 문항은 "지금 겪는 문제"를 말하고, 이 문항은 "앞으로 바라는 결과"를
    // 말한다 — 이후 결과 화면·리포트에서 이 답을 중심으로 보여줄 자리를 남겨 둔다.
    SurveyQuestion(
        key = "desired_change",
        titleRes = Res.string.survey_q3_title,
        descriptionRes = Res.string.survey_q3_description,
        options = listOf(
            SurveyOption("deeper_sleep", Res.string.survey_opt_deeper_sleep),
            SurveyOption("refreshed_waking", Res.string.survey_opt_refreshed_waking),
            SurveyOption("faster_sleep_onset", Res.string.survey_opt_faster_sleep_onset),
            SurveyOption("reduce_snoring", Res.string.survey_opt_reduce_snoring_goal),
        ),
    ),
)

/**
 * 설문 3페이지.
 *
 * 🎨 UI/UX 개편: 건너뛰기를 다시 넣었다 — 예전에는 "가치 제안 화면의 건너뛰기가 설문까지
 * 함께 건너뛰니 여기엔 필요 없다"는 이유로 의도적으로 뺐었는데(아래로 지금도 남겨 둔
 * 이유), 설문 중간에 들어온 사용자가 가치 제안 화면으로 돌아가지 않고도 바로 건너뛸 수
 * 있어야 한다는 요구로 다시 추가한다. 목적지는 가치 제안 화면의 건너뛰기와 동일하게
 * [onSkip] 에 맡긴다(AppScreens.kt에서 SignUpScreen으로 연결).
 *
 * 뒤로 가기는 **시스템 뒤로가기 하나로 처리한다.** 예전에는 2페이지부터 좌상단에 `<`
 * 아이콘이 나타났는데, 화면에 뒤로 가는 길이 둘(아이콘·시스템 제스처)이 되면서 아이콘이
 * 있는 페이지와 없는 페이지에서 상단 레이아웃이 달라지는 부작용만 남았다. 안드로이드에서
 * 뒤로 가기는 이미 모든 화면에 있는 동작이라 따로 그려 줄 이유가 없다.
 */
@Composable
fun OnboardingSurveyContent(
    onFinish: (Map<String, Set<String>>) -> Unit,
    onSkip: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { onboardingSurveyQuestions.size })
    val scope = rememberCoroutineScope()
    // 문항마다 답이 여러 개일 수 있으므로 String 하나가 아니라 Set 을 담는다.
    val answers = remember { mutableStateMapOf<String, Set<String>>() }
    val currentQuestion = onboardingSurveyQuestions[pagerState.currentPage]
    val currentAnswers = answers[currentQuestion.key].orEmpty()
    val canProceed = currentAnswers.size >= currentQuestion.minSelection

    // 첫 문항에서는 가로채지 않는다(enabled = false). 그래야 뒤로가기가 설문 밖,
    // 즉 가치 제안 화면으로 정상적으로 빠져나간다.
    PlatformBackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }

    // 설문은 읽고 고르는 화면이다. 앞뒤 화면(가치 제안·가입)은 일러스트가 주인공이라
    // 밤하늘 배경을 쓰지만, 여기서는 그림 위에 글자를 얹으면 선택지가 읽기 어려워진다.
    // 홈 화면과 같은 단색 배경을 쓴다.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SleepTheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SurveyProgress(
                    currentPage = pagerState.currentPage,
                    pageCount = onboardingSurveyQuestions.size,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onSkip) {
                    Text(
                        text = stringResource(Res.string.onboarding_skip),
                        style = MaterialTheme.typography.bodyText,
                        color = onBackground.copy(alpha = 0.7f),
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                // 아래 다음 버튼으로만 넘어간다. 스와이프로 건너뛰면 조건을 우회하게 된다.
                userScrollEnabled = false
            ) { page ->
                val question = onboardingSurveyQuestions[page]
                SurveyQuestionPage(
                    question = question,
                    selected = answers[question.key].orEmpty(),
                    onSelect = { option ->
                        val current = answers[question.key].orEmpty()
                        answers[question.key] = when {
                            // 다중 선택은 토글. 잘못 누른 것을 되돌릴 수 없으면 "모두 고르세요"가
                            // 함정이 된다.
                            !question.allowMultiple -> setOf(option)
                            option in current -> current - option
                            else -> current + option
                        }
                    }
                )
            }

            // 예전에는 답을 고르는 순간 다음 장으로 넘어갔다. 그래서 여러 개를 고를 수 없었고,
            // 잘못 눌러도 되돌릴 수 없었다. 넘기는 일은 이 버튼 하나가 맡는다.
            OnboardingButton(
                text = if (pagerState.currentPage == onboardingSurveyQuestions.lastIndex) stringResource(Res.string.common_done)
                else stringResource(Res.string.common_next),
                enabled = canProceed,
                onClick = {
                    if (pagerState.currentPage == onboardingSurveyQuestions.lastIndex) {
                        onFinish(answers.toMap())
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                }
            )
        }
    }
}

/** 트랙을 따라 진행률만큼 색이 채워지는 바. 문항이 몇 개 남았는지보다 "얼마나 왔는지"가
 * 더 잘 읽히도록 점/필 방식에서 바꿨다. */
@Composable
private fun SurveyProgress(currentPage: Int, pageCount: Int, modifier: Modifier = Modifier) {
    val fraction by animateFloatAsState(targetValue = (currentPage + 1) / pageCount.toFloat())
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(onBackground.copy(alpha = 0.2f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(primary, RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun SurveyQuestionPage(
    question: SurveyQuestion,
    selected: Set<String>,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(question.titleRes),
            style = MaterialTheme.typography.sectionTitle,
            color = onBackground
        )
        Text(
            text = stringResource(question.descriptionRes),
            style = MaterialTheme.typography.caption,
            color = onBackground.copy(alpha = 0.7f)
        )
        Spacer(Modifier.height(12.dp))
        question.options.forEach { option ->
            SelectableCard(
                text = stringResource(option.labelRes),
                isSelected = option.key in selected,
                onClick = { onSelect(option.key) },
            )
        }
    }
}
