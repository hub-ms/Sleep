package com.somniwave.app.ui.onboarding

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.diagnosis_cta
import com.somniwave.app.resources.diagnosis_disclaimer
import com.somniwave.app.resources.diagnosis_header_caption
import com.somniwave.app.resources.diagnosis_question_concern
import com.somniwave.app.resources.diagnosis_question_goal
import com.somniwave.app.resources.diagnosis_question_change
import com.somniwave.app.resources.diagnosis_question_presleep
import com.somniwave.app.resources.diagnosis_question_target_duration
import com.somniwave.app.resources.diagnosis_question_target_wake
import com.somniwave.app.resources.diagnosis_type_balanced
import com.somniwave.app.resources.diagnosis_type_maintenance
import com.somniwave.app.resources.diagnosis_type_noise
import com.somniwave.app.resources.diagnosis_type_onset
import com.somniwave.app.resources.diagnosis_type_quality
import com.somniwave.app.resources.survey_q2_title
import com.somniwave.app.resources.survey_q4_title
import com.somniwave.app.resources.survey_q5_title
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * 온보딩 마지막 설문 다음에 보여 주는 "설문으로 본 나의 수면".
 *
 * 카드 한 장에 설문 네 문항에서 고른 답을 정리하고, 그 아래에 참고용 결과 안내를 보여 준다.
 * 설문 답만으로 만든 참고용 결과라 맨 아래에 비진단 안내를 적고, [onStart] 로 가입/로그인 화면에 넘어간다.
 */
@Composable
fun OnboardingDiagnosisContent(
    diagnosis: OnboardingDiagnosis,
    onStart: () -> Unit,
) {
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
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.diagnosis_header_caption),
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                )
                Text(
                    text = stringResource(diagnosis.type.titleRes()),
                    style = MaterialTheme.typography.title,
                    color = SleepTheme.textPrimary,
                )

                Surface(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = SleepTheme.surface,
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().heightIn(min = 300.dp).padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val desiredChangeAnswer = diagnosis.desiredChangeKey
                            ?.let { optionLabel("desired_change", it) }
                            ?.let { stringResource(it) }
                        val concernAnswers = diagnosis.concerns
                            .mapNotNull { optionLabel("sleep_concern", it.key) }
                            .map { stringResource(it) }
                        val preSleepAnswers = diagnosis.preSleepBehaviorKeys.mapNotNull { key ->
                            optionLabel("pre_sleep_behavior", key)?.let { stringResource(it) }
                        }
                        val targetDurationAnswer = diagnosis.targetSleepMinutes
                            ?.let { "${((it.coerceIn(240, 720) + 30) / 60)}시간" }
                        val targetWakeAnswer = diagnosis.targetWakeTime?.takeIf { it.isNotBlank() }

                        // 사용자가 실제로 답한 항목만 표시한다. 미응답 질문을 "응답 없음"으로
                        // 채우지 않아 결과 카드가 불필요하게 길어지지 않도록 한다.
                        if (!desiredChangeAnswer.isNullOrBlank()) {
                            AnswerRow(
                                question = stringResource(Res.string.diagnosis_question_change),
                                answer = desiredChangeAnswer,
                            )
                        }
                        if (concernAnswers.isNotEmpty()) {
                            AnswerRow(
                                question = stringResource(Res.string.diagnosis_question_concern),
                                answer = concernAnswers.joinToString(", "),
                            )
                        }
                        if (preSleepAnswers.isNotEmpty()) {
                            AnswerRow(
                                question = stringResource(Res.string.diagnosis_question_presleep),
                                answer = preSleepAnswers.joinToString(", "),
                            )
                        }
                        if (targetDurationAnswer != null) {
                            AnswerRow(
                                question = stringResource(Res.string.diagnosis_question_target_duration),
                                answer = targetDurationAnswer,
                            )
                        }
                        if (!targetWakeAnswer.isNullOrBlank()) {
                            AnswerRow(
                                question = stringResource(Res.string.diagnosis_question_target_wake),
                                answer = targetWakeAnswer,
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(Res.string.diagnosis_disclaimer),
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OnboardingButton(
                text = stringResource(Res.string.diagnosis_cta),
                onClick = onStart,
            )
        }
    }
}

/** 문항 한 줄: 작은 질문 + 고른 답. */
@Composable
private fun AnswerRow(question: String, answer: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = question,
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
        Text(
            text = answer,
            style = MaterialTheme.typography.body,
            color = SleepTheme.textPrimary,
        )
    }
}

/** 설문 문항 [questionKey]의 보기 [optionKey] 문구. 설문 화면과 같은 정의를 쓴다. */
private fun optionLabel(questionKey: String, optionKey: String): StringResource? =
    onboardingSurveyQuestions.firstOrNull { it.key == questionKey }
        ?.options?.firstOrNull { it.key == optionKey }
        ?.labelRes

private fun DiagnosisType.titleRes(): StringResource = when (this) {
    DiagnosisType.ONSET -> Res.string.diagnosis_type_onset
    DiagnosisType.MAINTENANCE -> Res.string.diagnosis_type_maintenance
    DiagnosisType.NOISE_SENSITIVE -> Res.string.diagnosis_type_noise
    DiagnosisType.QUALITY -> Res.string.diagnosis_type_quality
    DiagnosisType.BALANCED -> Res.string.diagnosis_type_balanced
}
