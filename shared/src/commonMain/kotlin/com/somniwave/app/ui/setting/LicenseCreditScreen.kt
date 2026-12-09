package com.somniwave.app.ui.setting

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.app_info_licenses_title
import com.somniwave.app.resources.app_info_title
import com.somniwave.app.resources.app_info_app_name
import com.somniwave.app.resources.logo_moon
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

/**
 * 앱 정보 화면: 위에 앱 이름·버전(최신 여부), 아래에 오픈소스 라이선스 목록. 전체가 한 번에 스크롤된다.
 *
 * 예전에는 마이페이지에 "오픈소스 라이선스"와 "버전 정보" 두 행이 따로 있었다. 12-08 에 "앱 정보" 하나로 합쳤다.
 * 버전 행은 업데이트가 있을 때만 눌러서 스토어로 간다(최신이면 ViewModel 이 무시한다).
 */
@Composable
fun AppInfoContent(
    state: SettingContract.State,
    onVersionClick: () -> Unit,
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
        LibraryListSection(header = { AppInfoHeader(state = state, onVersionClick = onVersionClick) })
    }
}

@Composable
private fun AppInfoHeader(
    state: SettingContract.State,
    onVersionClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painterResource(Res.drawable.logo_moon),
                contentDescription = null,
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)),
            )
            Text(
                text = stringResource(Res.string.app_info_app_name),
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary,
            )
        }
        // 버전 행: "버전 정보 1.0.0" + 오른쪽 상태(확인 중 / 최신 / 업데이트 가능)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SleepTheme.surface)
                .clickable(onClick = onVersionClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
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
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(Res.string.app_info_licenses_title),
            style = MaterialTheme.typography.title,
            color = SleepTheme.textPrimary,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
    }
}

/** 플랫폼별 오픈소스 라이선스 목록(Android는 AboutLibraries 생성 파일을 읽는다). [header] 를 목록 맨 위에 함께 스크롤한다. */
@Composable
expect fun LibraryListSection(header: @Composable () -> Unit)
