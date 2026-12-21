package com.somniwave.app.ui.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import com.somniwave.app.ui.component.SurveyProgress
import com.somniwave.app.ui.alarm.CommonTimeSection
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import com.somniwave.app.platform.PlatformBackHandler
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.common_next
import com.somniwave.app.resources.survey_finish_cta
import com.somniwave.app.ui.theme.body
import com.somniwave.app.resources.survey_opt_6_7h
import com.somniwave.app.resources.survey_opt_7_8h
import com.somniwave.app.resources.survey_opt_deeper_sleep
import com.somniwave.app.resources.survey_opt_faster_sleep_onset
import com.somniwave.app.resources.survey_opt_frequent_waking
import com.somniwave.app.resources.survey_opt_music_before_sleep
import com.somniwave.app.resources.survey_opt_over_8h
import com.somniwave.app.resources.survey_opt_regular_rhythm
import com.somniwave.app.resources.survey_opt_refreshed_waking
import com.somniwave.app.resources.survey_opt_sleep_latency
import com.somniwave.app.resources.survey_opt_noise_sensitive
import com.somniwave.app.resources.survey_opt_phone_before_sleep
import com.somniwave.app.resources.survey_opt_read_before_sleep
import com.somniwave.app.resources.survey_opt_relax_before_sleep
import com.somniwave.app.resources.survey_opt_tired_on_waking
import com.somniwave.app.resources.survey_opt_under_6h
import com.somniwave.app.resources.survey_opt_work_before_sleep
import com.somniwave.app.resources.survey_q1_description
import com.somniwave.app.resources.survey_q1_title
import com.somniwave.app.resources.survey_q2_description
import com.somniwave.app.resources.survey_q2_title
import com.somniwave.app.resources.survey_q3_description
import com.somniwave.app.resources.survey_q3_title
import com.somniwave.app.resources.survey_q4_description
import com.somniwave.app.resources.survey_q4_title
import com.somniwave.app.resources.survey_q5_description
import com.somniwave.app.resources.survey_q5_title
import com.somniwave.app.ui.component.LargeSelectableCardHeight
import com.somniwave.app.ui.component.SelectableCard
import com.somniwave.app.ui.component.SleepGoalDurationSlider
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.launch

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

/** 온보딩 설문 문항 하나(저장 키, 질문, 보기). */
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
    // 1. 수면 목표(바라는 변화)
    SurveyQuestion(
        key = "desired_change",
        titleRes = Res.string.survey_q3_title,
        descriptionRes = Res.string.survey_q3_description,
        options = listOf(
            SurveyOption("faster_sleep_onset", Res.string.survey_opt_faster_sleep_onset),
            SurveyOption("deeper_sleep", Res.string.survey_opt_deeper_sleep),
            SurveyOption("refreshed_waking", Res.string.survey_opt_refreshed_waking),
            SurveyOption("regular_rhythm", Res.string.survey_opt_regular_rhythm),
        ),
    ),
    // 2. 잠과 관련한 고민
    SurveyQuestion(
        key = "sleep_concern",
        titleRes = Res.string.survey_q1_title,
        descriptionRes = Res.string.survey_q1_description,
        options = listOf(
            SurveyOption("sleep_latency", Res.string.survey_opt_sleep_latency),
            SurveyOption("frequent_waking", Res.string.survey_opt_frequent_waking),
            SurveyOption("tired_on_waking", Res.string.survey_opt_tired_on_waking),
            SurveyOption("noise_sensitive", Res.string.survey_opt_noise_sensitive),
        ),
        allowMultiple = true,
    ),
    // 3. 잠들기 직전 행동
    SurveyQuestion(
        key = "pre_sleep_behavior",
        titleRes = Res.string.survey_q4_title,
        descriptionRes = Res.string.survey_q4_description,
        options = listOf(
            SurveyOption("phone_before_sleep", Res.string.survey_opt_phone_before_sleep),
            SurveyOption("read_before_sleep", Res.string.survey_opt_read_before_sleep),
            SurveyOption("music_before_sleep", Res.string.survey_opt_music_before_sleep),
            SurveyOption("work_before_sleep", Res.string.survey_opt_work_before_sleep),
            SurveyOption("relax_before_sleep", Res.string.survey_opt_relax_before_sleep),
        ),
        allowMultiple = true,
    ),
    // 4. 목표 수면 시간. 추천 기본값을 미리 골라 다음을 바로 누를 수 있다.
    SurveyQuestion(
        key = "sleep_goal",
        titleRes = Res.string.survey_q2_title,
        descriptionRes = Res.string.survey_q2_description,
        // 목표 수면 시간과 목표 기상 시각을 한 화면에서 함께 설정한다.
        options = emptyList(),
    ),
)

/**
 * 설문 4페이지. 마지막 페이지에서 목표 수면 시간과 목표 기상 시각을 함께 설정한다.
 * 1~3번의 "나중에 할게요"는 현재 문항만 건너뛰며 전체 설문을 종료하지 않는다.
 */
@Composable
fun OnboardingSurveyContent(
    onFinish: (Map<String, Set<String>>) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { onboardingSurveyQuestions.size })
    val scope = rememberCoroutineScope()
    val answers = remember {
        mutableStateMapOf<String, Set<String>>().apply {
            put("sleep_goal", setOf("7_8h"))
            put("sleep_goal_minutes", setOf("480"))
            put("target_wake_time", setOf("07:00"))
        }
    }
    val currentQuestion = onboardingSurveyQuestions[pagerState.currentPage]
    val currentAnswers = answers[currentQuestion.key].orEmpty()
    val canProceed = if (currentQuestion.key == "sleep_goal") {
        !answers["sleep_goal_minutes"].isNullOrEmpty() && !answers["target_wake_time"].isNullOrEmpty()
    } else currentAnswers.size >= currentQuestion.minSelection

    PlatformBackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }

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
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SurveyProgress(
                    currentPage = pagerState.currentPage,
                    pageCount = onboardingSurveyQuestions.size,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${pagerState.currentPage + 1}/${onboardingSurveyQuestions.size}",
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                userScrollEnabled = false,
                beyondViewportPageCount = 3
            ) { page ->
                val question = onboardingSurveyQuestions[page]
                val pageSelected = answers[question.key].orEmpty()
                val goalMinutes = if (question.key == "sleep_goal") {
                    answers["sleep_goal_minutes"]?.firstOrNull()?.toIntOrNull()?.let {
                        ((it.coerceIn(240, 720) + 30) / 60) * 60
                    } ?: 480
                } else 480
                val wakeTime = if (question.key == "sleep_goal") {
                    answers["target_wake_time"]?.firstOrNull() ?: "07:00"
                } else "07:00"

                SurveyQuestionPage(
                    question = question,
                    selected = pageSelected,
                    selectedGoalMinutes = goalMinutes,
                    selectedWakeTime = wakeTime,
                    showSkipForQuestion = page < 3,
                    onSkipQuestion = {
                        if (page < onboardingSurveyQuestions.lastIndex) {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = page + 1,
                                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                                )
                            }
                        }
                    },
                    onSelect = { option ->
                        when {
                            option.startsWith("goalMinutes:") -> {
                                val minutes = option.substringAfter(':').toIntOrNull()?.coerceIn(240, 720) ?: 480
                                answers["sleep_goal_minutes"] = setOf((((minutes + 30) / 60) * 60).coerceIn(240, 720).toString())
                                answers["sleep_goal"] = setOf(
                                    when {
                                        minutes < 360 -> "under_6h"
                                        minutes < 420 -> "6_7h"
                                        minutes <= 540 -> "7_8h"
                                        else -> "over_8h"
                                    }
                                )
                            }
                            option.startsWith("wakeTime:") -> {
                                answers["target_wake_time"] = setOf(option.substringAfter(':'))
                            }
                            else -> {
                                val current = answers[question.key].orEmpty()
                                answers[question.key] = when {
                                    !question.allowMultiple -> setOf(option)
                                    option in current -> current - option
                                    else -> current + option
                                }
                            }
                        }
                    }
                )
            }

            if (pagerState.currentPage == onboardingSurveyQuestions.lastIndex) {
                Text(
                    text = "목표 수면 시간과 기상 시각은 나중에 언제든지 바꿀 수 있어요.",
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                )
            }
            OnboardingButton(
                text = if (pagerState.currentPage == onboardingSurveyQuestions.lastIndex) stringResource(Res.string.survey_finish_cta)
                else stringResource(Res.string.common_next),
                enabled = canProceed,
                onClick = {
                    if (pagerState.currentPage == onboardingSurveyQuestions.lastIndex) {
                        onFinish(answers.toMap())
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                pagerState.currentPage + 1
                            )
                        }
                    }
                }
            )
        }
    }
}

/** 설문 문항 한 페이지. 1~3번에는 현재 질문만 건너뛰는 링크를 표시한다. */
@Composable
private fun SurveyQuestionPage(
    question: SurveyQuestion,
    selected: Set<String>,
    selectedGoalMinutes: Int,
    selectedWakeTime: String,
    showSkipForQuestion: Boolean,
    onSkipQuestion: () -> Unit,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(question.titleRes),
            style = MaterialTheme.typography.title,
            color = SleepTheme.textPrimary
        )
        if (question.key != "sleep_goal") {
            Text(
                text = stringResource(question.descriptionRes),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textSecondary
            )
        }
        Spacer(Modifier.height(12.dp))
        if (question.key == "sleep_goal") {
            Text("목표 수면 시간", style = MaterialTheme.typography.body, color = SleepTheme.textPrimary)
            SleepGoalDurationSlider(
                valueMinutes = selectedGoalMinutes,
                onValueChange = { onSelect("goalMinutes:$it") },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(Res.string.survey_q5_title),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textPrimary,
            )
            Text(
                text = stringResource(Res.string.survey_q5_description),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
            )
            val parts = selectedWakeTime.split(":")
            val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
            val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(-30, -10, 10, 30).forEach { delta ->
                    val adjustedMinutes = (hour * 60 + minute + delta + 1440) % 1440
                    val label = if (delta < 0) "−${-delta}분" else "+${delta}분"
                    Surface(
                        modifier = Modifier.clickable {
                            onSelect("wakeTime:${(adjustedMinutes / 60).toString().padStart(2, '0')}:${(adjustedMinutes % 60).toString().padStart(2, '0')}")
                        },
                        shape = RoundedCornerShape(50),
                        color = SleepTheme.surface,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.caption,
                            color = SleepTheme.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            CommonTimeSection(
                pickerKey = "onboarding-target-wake-time",
                selectedHour = hour,
                selectedMinute = minute,
                isEnabled = true,
                shadowColor = SleepTheme.secondary,
                digitColor = SleepTheme.textPrimary,
                onChangeHour = { value -> onSelect("wakeTime:${value.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}") },
                onChangeMinute = { value, _ -> onSelect("wakeTime:${hour.toString().padStart(2, '0')}:${value.toString().padStart(2, '0')}") },
            )
        } else {
            question.options.forEach { option ->
                SelectableCard(
                    text = stringResource(option.labelRes),
                    isSelected = option.key in selected,
                    onClick = { onSelect(option.key) },
                    minHeight = LargeSelectableCardHeight,
                )
            }
            if (showSkipForQuestion) {
                TextButton(
                    onClick = onSkipQuestion,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        text = "나중에 할게요",
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                    )
                }
            }
        }
    }
}
