package com.soundsleeper.app.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.diagnosis_cta
import com.soundsleeper.app.resources.diagnosis_disclaimer
import com.soundsleeper.app.resources.diagnosis_header_caption
import com.soundsleeper.app.resources.diagnosis_answer_none
import com.soundsleeper.app.resources.diagnosis_question_concern
import com.soundsleeper.app.resources.diagnosis_question_goal
import com.soundsleeper.app.resources.diagnosis_question_change
import androidx.compose.material3.HorizontalDivider
import com.soundsleeper.app.resources.diagnosis_music_section_title
import com.soundsleeper.app.resources.diagnosis_subtitle
import com.soundsleeper.app.resources.diagnosis_type_balanced
import com.soundsleeper.app.resources.diagnosis_type_maintenance
import com.soundsleeper.app.resources.diagnosis_type_noise
import com.soundsleeper.app.resources.diagnosis_type_onset
import com.soundsleeper.app.resources.diagnosis_type_quality
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import com.soundsleeper.app.util.ResourceMapper
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * 온보딩 마지막 설문 다음에 보여 주는 "설문으로 본 나의 수면".
 *
 * 카드 한 장에 문항 3개와 각각 고른 답을 정리하고, 그 아래에 답에 맞춘 추천 음원을 보여 준다.
 * 같은 추천 음원이 홈 "오늘의 추천"에도 그대로 쓰인다. 설문 답만으로 만든 참고용 결과라 맨 아래에
 * "의학적 진단이 아니에요"를 적고, [onStart] 로 가입/로그인 화면에 넘어간다.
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(Res.string.diagnosis_header_caption),
                    style = MaterialTheme.typography.caption,
                    color = primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(diagnosis.type.titleRes()),
                    style = MaterialTheme.typography.sectionTitle,
                    color = onBackground,
                )
                Text(
                    text = stringResource(Res.string.diagnosis_subtitle),
                    style = MaterialTheme.typography.bodyText,
                    color = SleepTheme.textSecondary,
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = SleepTheme.cardFill,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val noAnswer = stringResource(Res.string.diagnosis_answer_none)
                        AnswerRow(
                            question = stringResource(Res.string.diagnosis_question_concern),
                            answer = diagnosis.concerns
                                .mapNotNull { optionLabel("sleep_concern", it.key) }
                                .map { stringResource(it) }
                                .joinToString("\n")
                                .ifEmpty { noAnswer },
                        )
                        AnswerRow(
                            question = stringResource(Res.string.diagnosis_question_goal),
                            answer = diagnosis.sleepGoalKey
                                ?.let { optionLabel("sleep_goal", it) }
                                ?.let { stringResource(it) } ?: noAnswer,
                        )
                        AnswerRow(
                            question = stringResource(Res.string.diagnosis_question_change),
                            answer = diagnosis.desiredChangeKey
                                ?.let { optionLabel("desired_change", it) }
                                ?.let { stringResource(it) } ?: noAnswer,
                        )
                        if (diagnosis.recommendedMusic.isNotEmpty()) {
                            HorizontalDivider(color = onBackground.copy(alpha = 0.12f))
                            Text(
                                text = stringResource(Res.string.diagnosis_music_section_title),
                                style = MaterialTheme.typography.bodyText,
                                fontWeight = FontWeight.Bold,
                                color = onBackground,
                            )
                            diagnosis.recommendedMusic.forEach { name -> RecommendedMusicRow(name) }
                        }
                    }
                }

                Text(
                    text = stringResource(Res.string.diagnosis_disclaimer),
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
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
            fontWeight = FontWeight.Bold,
            color = primary,
        )
        Text(
            text = answer,
            style = MaterialTheme.typography.bodyText,
            color = onBackground,
        )
    }
}

/** 추천 음원 한 줄(썸네일 + 제목). */
@Composable
private fun RecommendedMusicRow(musicName: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(
            painter = painterResource(ResourceMapper.getMusicImageRes(musicName)),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
        )
        Text(
            text = stringResource(ResourceMapper.getMusicTitleRes(musicName)),
            style = MaterialTheme.typography.bodyText,
            color = onBackground,
            maxLines = 1,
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
