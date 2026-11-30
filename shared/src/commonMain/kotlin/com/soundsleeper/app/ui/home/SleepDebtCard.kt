package com.soundsleeper.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.insight.SleepDebtCalculator
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.home_sleep_debt_bedtime
import com.soundsleeper.app.resources.home_sleep_debt_none
import com.soundsleeper.app.resources.home_sleep_debt_reminder_action
import com.soundsleeper.app.resources.home_sleep_debt_reminder_set
import com.soundsleeper.app.resources.home_sleep_debt_title
import com.soundsleeper.app.resources.home_sleep_debt_value
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource

/**
 * 홈 "수면 빚 + 취침 코칭" 카드.
 *
 * 최근 7일 측정 기록으로 쌓인 수면 빚과, 내일 알람에 맞춰 오늘 몇 시에 누우면 좋을지를 보여 준다.
 * "이 시각에 알림 받기"를 누르면 기존 취침 알림을 그 시각으로 맞춘다.
 */
@Composable
fun SleepDebtCard(
    debt: SleepDebtCalculator.Debt,
    wakeTime: LocalTime,
    reminderTime: LocalTime?,
    onSetReminder: (LocalTime) -> Unit,
) {
    val bedtime = SleepDebtCalculator.recommendedBedtime(wakeTime, debt)
    val isReminderSet = reminderTime == bedtime
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SleepTheme.surface, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(Res.string.home_sleep_debt_title),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
        Text(
            text = if (debt.debtMinutes > 0) {
                stringResource(Res.string.home_sleep_debt_value, debt.debtMinutes / 60, debt.debtMinutes % 60)
            } else {
                stringResource(Res.string.home_sleep_debt_none)
            },
            style = MaterialTheme.typography.sectionTitle,
            color = if (debt.debtMinutes >= 120) SleepTheme.warning else SleepTheme.onBackground,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(
                    Res.string.home_sleep_debt_bedtime,
                    wakeTime.hour.toString().padStart(2, '0'),
                    wakeTime.minute.toString().padStart(2, '0'),
                ),
                style = MaterialTheme.typography.bodyText,
                color = SleepTheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = { if (!isReminderSet) onSetReminder(bedtime) },
                shape = RoundedCornerShape(50),
                color = if (isReminderSet) SleepTheme.primary.copy(alpha = 0.15f) else SleepTheme.primary,
            ) {
                Text(
                    text = stringResource(
                        if (isReminderSet) Res.string.home_sleep_debt_reminder_set else Res.string.home_sleep_debt_reminder_action
                    ),
                    style = MaterialTheme.typography.caption,
                    fontWeight = FontWeight.Bold,
                    color = if (isReminderSet) SleepTheme.primary else SleepTheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
