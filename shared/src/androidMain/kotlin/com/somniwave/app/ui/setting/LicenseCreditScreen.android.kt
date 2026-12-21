@file:OptIn(ExperimentalStdlibApi::class)

package com.somniwave.app.ui.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.common_close
import com.somniwave.app.resources.license_content_empty
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.ui.component.DialogAction
import com.mikepenz.aboutlibraries.entity.Library
import com.mikepenz.aboutlibraries.ui.compose.android.produceLibraries
import com.mikepenz.aboutlibraries.ui.compose.util.strippedLicenseContent
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import org.jetbrains.compose.resources.stringResource

// 안드로이드에서는 AboutLibraries Gradle 플러그인이 빌드 시 res/raw/aboutlibraries.json을 생성한다.
// 리소스를 이름으로 찾는 produceLibraries() 기본 오버로드는 릴리스 빌드의 R8 최적화/리소스 축소
// (isMinifyEnabled, isShrinkResources)에서 해당 raw 리소스가 제거되거나 이름이 바뀌면 목록이 비어버린다.
// 따라서 컴파일 시점에 ID가 확정되는 produceLibraries(resId) 오버로드를 사용한다.
// 로딩이 끝나기 전에는 libs가 null이며, 이때는 빈 목록을 그린다.
//
// 라이브러리가 제공하는 LibrariesContainer 대신 목록을 직접 그린다. 기본 UI는 행을 눌러야
// 액션이 펼쳐지는 데다(detailMode = Inline) 버튼 라벨이 영문 Source/Website/View license 라서,
// "누르지 않아도 링크가 보이게" 하려면 어차피 행을 통째로 대체해야 한다. 데이터 모델(Library)만
// 쓰면 앱 테마와 문구를 그대로 맞출 수 있다.
/**
 * 🎨 UI/UX 개편: "카드 1개 안에 세로 나열" — 라이브러리마다 따로 떠 있던 [SettingCard]를
 * 걷어내고, 마이페이지 메뉴와 같은 배경(`surface.copy(0.4f)` + 24dp 라운드)을 쓰는 카드
 * 1개로 감싼다. 목록이 길어(의존 라이브러리 수십 개) `LazyColumn` 가상화는 그대로 유지하고,
 * 행 사이는 [HorizontalDivider]로만 구분한다.
 */
@Composable
actual fun LibraryListSection(header: @Composable () -> Unit) {
    // 리소스 id 는 :androidApp 이 넘겨준다 (AboutLibrariesRes 주석 참고).
    val resId = AboutLibrariesRes.rawResId
    val libs = if (resId != null) produceLibraries(resId).value else null
    // AndroidX 와 JetBrains Compose 포크처럼 같은 이름으로 여러 번 잡히는 항목은 하나만 보여 준다.
    val libraries = remember(libs) {
        libs?.libraries.orEmpty()
            .sortedBy { it.name.lowercase() }
            .distinctBy { it.name.trim().lowercase() }
    }

    // 위쪽 앱 정보(header)와 아래 라이선스 목록을 한 번에 스크롤한다.
    val cardColor = SleepTheme.surface.copy(alpha = 0.4f)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
    ) {
        item(key = "app_info_header") { header() }
        itemsIndexed(libraries, key = { _, library -> library.uniqueId + (library.artifactVersion ?: "") }) { index, library ->
            val top = if (index == 0) 24.dp else 0.dp
            val bottom = if (index == libraries.lastIndex) 24.dp else 0.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardColor, RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
            ) {
                if (index > 0) HorizontalDivider(color = SleepTheme.background)
                LibraryRow(library)
            }
        }
    }
}

/** 오픈소스 라이브러리 한 줄(이름, 버전, 라이선스). */
@Composable
@ExperimentalStdlibApi
private fun LibraryRow(library: Library) {
    val author = library.developers.mapNotNull { it.name }.filter { it.isNotBlank() }
        .joinToString(", ")
        .ifBlank { library.organization?.name.orEmpty() }
    val licenseNames = library.licenses.joinToString(", ") { it.spdxId ?: it.name }
    var showLicenseDetail by remember { mutableStateOf(false) }

    if (showLicenseDetail) {
        LibraryLicenseDialog(library = library, onDismiss = { showLicenseDetail = false })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showLicenseDetail = true }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = library.name,
                style = MaterialTheme.typography.body,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            library.artifactVersion?.let { version ->
                Text(
                    text = version,
                    style = MaterialTheme.typography.caption,
                    color = primary
                )
            }
        }

        if (author.isNotBlank()) {
            Text(
                text = author,
                style = MaterialTheme.typography.caption,
                color = Color.White
            )
        }
        if (licenseNames.isNotBlank()) {
            Text(
                text = licenseNames,
                style = MaterialTheme.typography.caption,
                color = Color.White
            )
        }

        // 링크는 제거했다. 라이선스 전문은 행 전체를 누르면 다이얼로그로 보여주고,
        // 소스 코드 링크는 제거하여 불필요한 외부 이동을 방지한다.
    }
}

/** 라이브러리 행을 누르면 웹사이트로 나가는 대신 여기서 라이선스 전문을 바로 보여준다. */
@Composable
private fun LibraryLicenseDialog(library: Library, onDismiss: () -> Unit) {
    val emptyLicense = stringResource(Res.string.license_content_empty)
    CustomDialog(
        onDismissRequest = onDismiss,
        title = library.name,
        useFullWidth = true,
        scrollableBody = true,
        confirm = DialogAction(
            text = stringResource(Res.string.common_close),
            onClick = onDismiss,
        ),
    ) {
        library.artifactVersion?.let { version ->
            Text(
                text = version,
                style = MaterialTheme.typography.caption,
                color = Color.White.copy(alpha = 0.7f)
            )
        }
        Text(
            text = library.strippedLicenseContent.ifBlank { emptyLicense },
            style = MaterialTheme.typography.caption,
            color = Color.White,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
