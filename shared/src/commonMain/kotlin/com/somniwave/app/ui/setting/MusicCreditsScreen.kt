package com.somniwave.app.ui.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.somniwave.app.ui.component.ScreenTopBar
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title

private data class MusicCredit(
    val title: String,
    val creator: String,
    val sourceUrl: String,
    val license: String,
    val licenseUrl: String,
    val attributionNote: String? = null,
)

// 요청된 4개 CC BY 음원과 출처 표시를 권장하는 Satie 녹음만 노출한다.
// 출처 URL과 라이선스 URL을 분리해 사용자가 각각 확인할 수 있도록 한다.
private val musicCredits = listOf(
    MusicCredit(
        title = "생상스 - 백조 (The Swan)",
        creator = "Camille Saint-Saëns (작곡) · Markus Staab (피아노 연주)",
        sourceUrl = "https://musopen.org/music/1454-the-carnival-of-the-animals/",
        license = "Creative Commons Attribution 3.0 (CC BY 3.0)",
        licenseUrl = "https://creativecommons.org/licenses/by/3.0/",
    ),
    MusicCredit(
        title = "잠수함 (Sinking Submarine)",
        creator = "gkillhour (Gabriel Killhour)",
        sourceUrl = "https://freesound.org/people/gkillhour/sounds/267223/",
        license = "Creative Commons Attribution 4.0 (CC BY 4.0)",
        licenseUrl = "https://creativecommons.org/licenses/by/4.0/",
    ),
    MusicCredit(
        title = "열대우림 (Amazon Jungle - Night)",
        creator = "RTB45",
        sourceUrl = "https://freesound.org/people/RTB45/sounds/473570/",
        license = "Creative Commons Attribution 4.0 (CC BY 4.0)",
        licenseUrl = "https://creativecommons.org/licenses/by/4.0/",
    ),
    MusicCredit(
        title = "선풍기 소리 (Electric Fan Contact Mic)",
        creator = "Morphic__",
        sourceUrl = "https://freesound.org/people/Morphic__/sounds/644983/",
        license = "Creative Commons Attribution 4.0 (CC BY 4.0)",
        licenseUrl = "https://creativecommons.org/licenses/by/4.0/",
    ),
    MusicCredit(
        title = "사티 - 짐노페디 1번 (Gymnopédie No. 1)",
        creator = "Erik Satie (작곡) · Robin Alciatore (녹음/공개자)",
        sourceUrl = "https://commons.wikimedia.org/wiki/File:Erik_Satie_-_gymnopedies_-_la_1_ere._lent_et_douloureux.ogg",
        license = "Public Domain (공개 선언; 버전 번호 없음)",
        licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
        attributionNote = "Public Domain 음원이며, 원본 공개자가 Musopen 출처 표기를 권장합니다.",
    ),
)

@Composable
fun MusicCreditsContent(onBackClick: () -> Unit = {}) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxSize().background(SleepTheme.background)) {
        ScreenTopBar(title = "수면 음원 출처", onBackClick = onBackClick)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "출처 표시가 필요한 음원 4곡과 출처 표시를 권장하는 Public Domain 음원 1곡입니다.",
                style = MaterialTheme.typography.body,
                color = SleepTheme.textSecondary,
            )
            musicCredits.forEachIndexed { index, credit ->
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SleepTheme.surface).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("${index + 1}. ${credit.title}", style = MaterialTheme.typography.title, color = SleepTheme.textPrimary)
                    Text("원저자: ${credit.creator}", style = MaterialTheme.typography.body, color = SleepTheme.textPrimary)
                    Text("라이선스: ${credit.license}", style = MaterialTheme.typography.body, color = SleepTheme.textPrimary)
                    Text(
                        "원본 출처 열기",
                        modifier = Modifier.clickable { runCatching { uriHandler.openUri(credit.sourceUrl) } }.padding(vertical = 3.dp),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.primary,
                    )
                    Text(
                        "라이선스 전문 열기",
                        modifier = Modifier.clickable { runCatching { uriHandler.openUri(credit.licenseUrl) } }.padding(vertical = 3.dp),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.primary,
                    )
                    credit.attributionNote?.let {
                        Text(it, style = MaterialTheme.typography.caption, color = SleepTheme.textSecondary)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
