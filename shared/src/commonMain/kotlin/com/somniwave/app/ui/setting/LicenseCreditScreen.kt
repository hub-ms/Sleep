package com.somniwave.app.ui.setting

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.app_info_app_name
import com.somniwave.app.resources.app_info_copyright
import com.somniwave.app.resources.app_info_medical_disclaimer
import com.somniwave.app.resources.app_info_subscription_guide
import com.somniwave.app.resources.app_info_title
import com.somniwave.app.resources.app_info_licenses_title
import com.somniwave.app.resources.common_privacy_policy
import com.somniwave.app.resources.common_terms_of_service
import com.somniwave.app.resources.music_credits_title
import com.somniwave.app.resources.logo_moon
import com.somniwave.app.resources.logo_wave
import com.somniwave.app.resources.mypage_version_info
import com.somniwave.app.resources.setting_version_checking
import com.somniwave.app.resources.setting_version_latest
import com.somniwave.app.resources.setting_version_update_available
import com.somniwave.app.ui.component.ScreenTopBar
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** 앱 정보 화면: 법률 문서·오픈소스·음원 출처·고객지원을 독립 메뉴로 제공한다. */
@Composable
fun AppInfoContent(
    state: SettingContract.State,
    onVersionClick: () -> Unit,
    onTermsClick: () -> Unit = {},
    onPrivacyClick: () -> Unit = {},
    onOpenSourceLicensesClick: () -> Unit = {},
    onMusicCreditsClick: () -> Unit = {},
    onSupportClick: () -> Unit = {},
    onBackClick: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SleepTheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenTopBar(
            title = stringResource(Res.string.app_info_title),
            onBackClick = onBackClick,
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppInfoBrandHeader()
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SleepTheme.surface),
            ) {
                AppInfoMenuRow(stringResource(Res.string.common_terms_of_service), onTermsClick)
                HorizontalDivider(color = SleepTheme.background)
                AppInfoMenuRow(stringResource(Res.string.common_privacy_policy), onPrivacyClick)
                HorizontalDivider(color = SleepTheme.background)
                AppInfoMenuRow(stringResource(Res.string.app_info_licenses_title), onOpenSourceLicensesClick)
                HorizontalDivider(color = SleepTheme.background)
                AppInfoMenuRow(stringResource(Res.string.music_credits_title), onMusicCreditsClick)
                HorizontalDivider(color = SleepTheme.background)
                AppInfoMenuRow("고객지원", onSupportClick, trailingText = "contact@somniwave-official.com")
            }
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SleepTheme.surface),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onVersionClick).padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.mypage_version_info) +
                            state.currentVersion.displayVersion().let { if (it.isEmpty()) "" else " $it" },
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = when {
                            state.isCheckingVersion -> stringResource(Res.string.setting_version_checking)
                            state.isLatestVersion -> stringResource(Res.string.setting_version_latest)
                            else -> stringResource(Res.string.setting_version_update_available)
                        },
                        style = MaterialTheme.typography.caption,
                        color = if (!state.isCheckingVersion && !state.isLatestVersion) SleepTheme.primary else SleepTheme.textSecondary,
                    )
                }
            }
            Text(stringResource(Res.string.app_info_copyright), style = MaterialTheme.typography.caption, color = SleepTheme.textSecondary)
            Text(stringResource(Res.string.app_info_subscription_guide), style = MaterialTheme.typography.caption, color = SleepTheme.textSecondary)
            Text(stringResource(Res.string.app_info_medical_disclaimer), style = MaterialTheme.typography.caption, color = SleepTheme.textSecondary)
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun AppInfoBrandHeader() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            Image(painter = painterResource(Res.drawable.logo_moon), contentDescription = null, modifier = Modifier.size(112.dp))
            Image(painter = painterResource(Res.drawable.logo_wave), contentDescription = null, modifier = Modifier.size(112.dp))
        }
        Text(stringResource(Res.string.app_info_app_name), style = MaterialTheme.typography.title, color = SleepTheme.textPrimary)
    }
}

@Composable
private fun AppInfoMenuRow(label: String, onClick: () -> Unit, trailingText: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.body, color = SleepTheme.textPrimary, modifier = Modifier.weight(1f))
        if (trailingText != null) {
            Text(trailingText, style = MaterialTheme.typography.caption, color = SleepTheme.textSecondary)
        } else {
            Text("›", style = MaterialTheme.typography.title, color = SleepTheme.textSecondary)
        }
    }
}

/** 오픈소스 라이선스는 앱 정보 메뉴와 분리된 독립 화면에서 제공한다. */
@Composable
fun OpenSourceLicensesContent(onBackClick: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().background(SleepTheme.background).statusBarsPadding().navigationBarsPadding()) {
        ScreenTopBar(title = stringResource(Res.string.app_info_licenses_title), onBackClick = onBackClick)
        LibraryListSection(header = {})
    }
}

/** 플랫폼별 오픈소스 라이선스 목록(Android는 AboutLibraries 생성 파일을 읽는다). */
@Composable
expect fun LibraryListSection(header: @Composable () -> Unit)
