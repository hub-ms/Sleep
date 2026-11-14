package com.soundsleeper.app.ui.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.app_info_title
import com.soundsleeper.app.resources.setting_version_checking
import com.soundsleeper.app.resources.setting_version_current
import com.soundsleeper.app.resources.setting_version_latest
import com.soundsleeper.app.resources.setting_version_update_available
import com.soundsleeper.app.ui.component.ScreenTopBar
import com.soundsleeper.app.ui.theme.SleepTheme
import org.jetbrains.compose.resources.stringResource

/**
 * 앱 정보 화면 — 버전 상태 + 오픈소스 라이선스 목록.
 *
 * 예전에는 Scaffold + 상단 탭으로 "오픈소스"/"음원 크레딧" 두 화면을 묶어 뒀다. 음원 크레딧 쪽은
 * 이 파일에 하드코딩된 곡 제목 문자열 목록일 뿐 저자·라이선스 정보가 없어서 크레딧 역할을 하지
 * 못했고, 그 하나 때문에 탭 하나짜리 상단바가 남아 있었다. 크레딧을 걷어내고 라이브러리 목록만
 * 바로 보여준다.
 *
 * 배경은 다른 화면과 같은 SleepTheme.background 를 쓰고, 상태바 패딩과 상단바를 둔다.
 * 예전에는 셋 다 없어서 이 화면만 앱에서 떨어져 보였다.
 *
 * 🎨 UI/UX 개편: "오픈소스 라이선스 + 버전을 앱 정보 화면 하나로" — 예전에는 마이페이지에서
 * 두 행(라이선스/버전)이 각각 다른 화면·인라인 상태로 흩어져 있었다. 버전 섹션을 라이선스
 * 목록 위에 붙여 한 화면으로 합친다.
 */
@Composable
fun AppInfoContent(
    currentVersion: String,
    isLatestVersion: Boolean,
    isCheckingVersion: Boolean,
    onOpenStorePage: () -> Unit,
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
        SettingItem(
            title = stringResource(Res.string.setting_version_current, currentVersion),
            trailingText = when {
                isCheckingVersion -> stringResource(Res.string.setting_version_checking)
                isLatestVersion -> stringResource(Res.string.setting_version_latest)
                else -> stringResource(Res.string.setting_version_update_available)
            },
            onClick = onOpenStorePage,
        )
        LibraryListSection()
    }
}

@Composable
expect fun LibraryListSection()
