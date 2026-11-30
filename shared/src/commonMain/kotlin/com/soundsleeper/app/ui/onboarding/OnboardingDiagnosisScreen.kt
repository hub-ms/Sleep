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
import com.soundsleeper.app.resources.diagnosis_concern_frequent_waking_body
import com.soundsleeper.app.resources.diagnosis_concern_frequent_waking_help
import com.soundsleeper.app.resources.diagnosis_concern_frequent_waking_title
import com.soundsleeper.app.resources.diagnosis_concern_noise_body
import com.soundsleeper.app.resources.diagnosis_concern_noise_help
import com.soundsleeper.app.resources.diagnosis_concern_noise_title
import com.soundsleeper.app.resources.diagnosis_concern_sleep_latency_body
import com.soundsleeper.app.resources.diagnosis_concern_sleep_latency_help
import com.soundsleeper.app.resources.diagnosis_concern_sleep_latency_title
import com.soundsleeper.app.resources.diagnosis_concern_tired_body
import com.soundsleeper.app.resources.diagnosis_concern_tired_help
import com.soundsleeper.app.resources.diagnosis_concern_tired_title
import com.soundsleeper.app.resources.diagnosis_cta
import com.soundsleeper.app.resources.diagnosis_disclaimer
import com.soundsleeper.app.resources.diagnosis_goal_section_title
import com.soundsleeper.app.resources.diagnosis_goal_sleep_format
import com.soundsleeper.app.resources.diagnosis_header_caption
import com.soundsleeper.app.resources.diagnosis_music_section_title
import com.soundsleeper.app.resources.diagnosis_subtitle
import com.soundsleeper.app.resources.diagnosis_type_balanced
import com.soundsleeper.app.resources.diagnosis_type_maintenance
import com.soundsleeper.app.resources.diagnosis_type_noise
import com.soundsleeper.app.resources.diagnosis_type_onset
import com.soundsleeper.app.resources.diagnosis_type_quality
import com.soundsleeper.app.resources.diagnosis_balanced_body
import com.soundsleeper.app.resources.diagnosis_help_prefix
import com.soundsleeper.app.resources.survey_opt_6_7h
import com.soundsleeper.app.resources.survey_opt_7_8h
import com.soundsleeper.app.resources.survey_opt_deeper_sleep
import com.soundsleeper.app.resources.survey_opt_faster_sleep_onset
import com.soundsleeper.app.resources.survey_opt_over_8h
import com.soundsleeper.app.resources.survey_opt_refreshed_waking
import com.soundsleeper.app.resources.survey_opt_regular_rhythm
import com.soundsleeper.app.resources.survey_opt_under_6h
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
 * 온보딩 마지막 설문 다음에 보여 주는 맞춤 진단 결과.
 *
 * 설문 답만으로 만든 참고용 결과라 맨 아래에 "의학적 진단이 아니에요"를 적는다. 대표 유형 →
 * 고민별 카드(왜 그런지 + 솜니웨이브가 무엇을 해 주는지) → 목표 → 추천 음원 순으로 보여 주고,
 * [onStart] 로 가입/로그인 화면에 넘어간다.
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

                if (diagnosis.concerns.isEmpty()) {
                    DiagnosisCard(
                        title = stringResource(Res.string.diagnosis_type_balanced),
                        body = stringResource(Res.string.diagnosis_balanced_body),
                        help = null,
                    )
                } else {
                    diagnosis.concerns.forEach { concern ->
                        val text = concern.texts()
                        DiagnosisCard(
                            title = stringResource(text.title),
                            body = stringResource(text.body),
                            help = stringResource(text.help),
                        )
                    }
                }

                val goalLines = listOfNotNull(
                    diagnosis.sleepGoalKey?.let { sleepGoalLabel(it) }?.let {
                        stringResource(Res.string.diagnosis_goal_sleep_format, stringResource(it))
                    },
                    diagnosis.desiredChangeKey?.let { desiredChangeLabel(it) }?.let { stringResource(it) },
                )
                if (goalLines.isNotEmpty()) {
                    SectionCard(title = stringResource(Res.string.diagnosis_goal_section_title)) {
                        goalLines.forEach { line ->
                            Text(
                                text = "· $line",
                                style = MaterialTheme.typography.bodyText,
                                color = onBackground,
                            )
                        }
                    }
                }

                if (diagnosis.recommendedMusic.isNotEmpty()) {
                    SectionCard(title = stringResource(Res.string.diagnosis_music_section_title)) {
                        diagnosis.recommendedMusic.forEach { name -> RecommendedMusicRow(name) }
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

/** 고민 하나의 결과 카드: 제목, 왜 그런지, 솜니웨이브가 도와줄 것. */
@Composable
private fun DiagnosisCard(title: String, body: String, help: String?) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.cardFill,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyText,
                fontWeight = FontWeight.Bold,
                color = onBackground,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.caption,
                color = onBackground.copy(alpha = 0.8f),
            )
            if (help != null) {
                Text(
                    text = stringResource(Res.string.diagnosis_help_prefix, help),
                    style = MaterialTheme.typography.caption,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                )
            }
        }
    }
}

/** 제목이 있는 카드(목표·추천 음원). */
@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.cardFill,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyText,
                fontWeight = FontWeight.Bold,
                color = onBackground,
            )
            content()
        }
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

private fun DiagnosisType.titleRes(): StringResource = when (this) {
    DiagnosisType.ONSET -> Res.string.diagnosis_type_onset
    DiagnosisType.MAINTENANCE -> Res.string.diagnosis_type_maintenance
    DiagnosisType.NOISE_SENSITIVE -> Res.string.diagnosis_type_noise
    DiagnosisType.QUALITY -> Res.string.diagnosis_type_quality
    DiagnosisType.BALANCED -> Res.string.diagnosis_type_balanced
}

private data class ConcernTexts(val title: StringResource, val body: StringResource, val help: StringResource)

private fun DiagnosisConcern.texts(): ConcernTexts = when (this) {
    DiagnosisConcern.SLEEP_LATENCY -> ConcernTexts(
        Res.string.diagnosis_concern_sleep_latency_title,
        Res.string.diagnosis_concern_sleep_latency_body,
        Res.string.diagnosis_concern_sleep_latency_help,
    )
    DiagnosisConcern.FREQUENT_WAKING -> ConcernTexts(
        Res.string.diagnosis_concern_frequent_waking_title,
        Res.string.diagnosis_concern_frequent_waking_body,
        Res.string.diagnosis_concern_frequent_waking_help,
    )
    DiagnosisConcern.NOISE_SENSITIVE -> ConcernTexts(
        Res.string.diagnosis_concern_noise_title,
        Res.string.diagnosis_concern_noise_body,
        Res.string.diagnosis_concern_noise_help,
    )
    DiagnosisConcern.TIRED_ON_WAKING -> ConcernTexts(
        Res.string.diagnosis_concern_tired_title,
        Res.string.diagnosis_concern_tired_body,
        Res.string.diagnosis_concern_tired_help,
    )
}

private fun sleepGoalLabel(key: String): StringResource? = when (key) {
    "under_6h" -> Res.string.survey_opt_under_6h
    "6_7h" -> Res.string.survey_opt_6_7h
    "7_8h" -> Res.string.survey_opt_7_8h
    "over_8h" -> Res.string.survey_opt_over_8h
    else -> null
}

private fun desiredChangeLabel(key: String): StringResource? = when (key) {
    "faster_sleep_onset" -> Res.string.survey_opt_faster_sleep_onset
    "deeper_sleep" -> Res.string.survey_opt_deeper_sleep
    "refreshed_waking" -> Res.string.survey_opt_refreshed_waking
    "regular_rhythm" -> Res.string.survey_opt_regular_rhythm
    else -> null
}
