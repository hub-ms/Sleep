@file:OptIn(ExperimentalStdlibApi::class)

package com.somniwave.app.ui.setting

import androidx.compose.foundation.text.ClickableText
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.graphics.Color
import com.somniwave.app.domain.model.LegalTableRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.somniwave.app.domain.model.LegalDocument
import com.somniwave.app.domain.model.LegalSection
import com.somniwave.app.enum_.LegalType
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.common_back
import com.somniwave.app.resources.common_privacy_policy
import com.somniwave.app.resources.common_terms_of_service
import com.somniwave.app.resources.common_retry
import com.somniwave.app.resources.legal_effective_date_format
import com.somniwave.app.resources.legal_load_failed
import com.somniwave.app.resources.legal_loading
import com.somniwave.app.resources.legal_quick_nav
import com.somniwave.app.resources.legal_scroll_to_top
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import com.somniwave.app.resources.ic_caret_up
import com.somniwave.app.ui.component.LoadingIndicator
import com.somniwave.app.ui.component.ScreenTopBar
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme.background
import com.somniwave.app.ui.theme.SleepTheme.surface
import com.somniwave.app.ui.theme.SleepTheme.textSecondary
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

/**
 * 화면에 보이는 문서 이름.
 *
 * 예전에는 `LegalType` 생성자에 한국어 문자열로 박혀 있어서 영어 로케일에서도 "이용약관"
 * 으로 남았다. 공용 enum 에 UI 리소스를 들이지 않으려고 확장으로 분리했다.
 */
private val LegalType.titleRes: StringResource
    get() = when (this) {
        LegalType.TERMS -> Res.string.common_terms_of_service
        LegalType.PRIVACY -> Res.string.common_privacy_policy
    }

/**
 * 약관·개인정보처리방침 화면.
 *
 * 문서는 JSON 으로 받아 네이티브로 그린다. 뒤는 3단 폴백(원격 → 캐시 → 번들)이 받치므로
 * 서버가 죽어 있거나 기기가 오프라인이어도 화면은 항상 내용을 보여준다.
 *
 * 예전에는 Notion 공개 페이지를 웹뷰로 먼저 띄우고 실패하면 여기로 떨어지게 돼 있었다.
 * 그런데 그 주소들은 발행된 적이 없었고, Notion 은 미발행 주소에도 404 가 아니라 200 과
 * 함께 자사 마케팅 셸을 돌려준다. 웹뷰 입장에서는 "성공"이라 폴백이 영영 불리지 않았고,
 * 사용자에게는 빈 화면만 남았다. 웹 원문은 Notion 에 그대로 두되 앱은 읽지 않는다
 * ([LegalType] 참고).
 */
@Composable
fun LegalContent(
    type: LegalType,
    state: LegalUiState,
    onRetry: () -> Unit,
    onBackClick: (() -> Unit)? = null,
) {
    when (state) {
        LegalUiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LoadingIndicator()
                Text(
                    text = stringResource(Res.string.legal_loading),
                    style = MaterialTheme.typography.caption,
                    color = textSecondary,
                )
            }
        }
        LegalUiState.Error -> LegalErrorView(onRetry = onRetry, onBackClick = onBackClick)
        is LegalUiState.Success -> LegalDocumentContent(
            title = stringResource(type.titleRes),
            document = state.document,
            onBackClick = onBackClick,
        )
    }
}

/** 불러온 약관 문서를 제목·시행일·조항 순으로 그린다. */
@Composable
private fun LegalDocumentContent(
    title: String,
    document: LegalDocument,
    onBackClick: (() -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // 첫 항목이 조금이라도 밀려 올라갔으면 "맨 위"가 아니다. derivedStateOf 로 감싸서
    // 스크롤 픽셀이 바뀔 때마다 화면 전체가 다시 그려지지 않게 한다.
    val showScrollTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 🎨 UI/UX 개편: 이 화면 전용 "뒤로가기 Row + 제목" 헤더를 다른 설정 화면들과
            // 같은 공용 ScreenTopBar(상단 왼쪽 화살표 + 가운데 제목)로 교체. 날짜 캡션은
            // ScreenTopBar가 다루지 않는 이 화면만의 정보라 그 아래에 별도로 둔다.
            if (onBackClick != null) {
                ScreenTopBar(title = title, onBackClick = onBackClick)
            }
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = if (onBackClick != null) 0.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onBackClick == null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.title,
                        color = SleepTheme.textPrimary
                    )
                }
                Text(
                    text = stringResource(
                        Res.string.legal_effective_date_format,
                        document.effectiveDate,
                        document.updatedDate,
                    ),
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary
                )
            }

            LazyColumn(
                state = listState,
                // fillMaxSize 는 헤더가 커지면 남는 높이가 0이 될 수 있다.
                // weight 로 남은 공간을 명시적으로 가져간다.
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)
            ) {
                // 머리말(첫 조항 앞 본문)은 목차보다 먼저 — 원문(웹 페이지)과 같은 순서.
                if (document.intro.isNotEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            document.intro.forEach { paragraph ->
                                LegalRichText(
                                    text = paragraph,
                                    style = MaterialTheme.typography.body,
                                    color = SleepTheme.textSecondary,
                                )
                            }
                        }
                    }
                }
                item {
                    // 빠른 이동 목록을 헤더에 고정하지 않고 첫 항목으로 둔 이유: 조항이 11~12개라
                    // 세로로 세우면 화면을 다 차지해서, 본문과 함께 위로 밀려 사라지는 편이 낫다.
                    QuickNavList(
                        sections = document.sections,
                        onSectionClick = { index ->
                            // 앞에 목차(와 머리말) 항목이 있어 본문 인덱스는 그만큼 밀린다.
                            val offset = if (document.intro.isNotEmpty()) 2 else 1
                            scope.launch { listState.animateScrollToItem(index + offset) }
                        }
                    )
                }
                items(document.sections, key = {it.number}) { section ->
                    LegalSectionBlock(section)
                    HorizontalDivider(color = SleepTheme.textTertiary)
                }
                item {
                    LegalRichText(
                        text = document.footerNote,
                        modifier = Modifier.padding(top = 20.dp, bottom = 16.dp),
                        style = MaterialTheme.typography.caption,
                        color = SleepTheme.textTertiary
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showScrollTop,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClickLabel = stringResource(Res.string.legal_scroll_to_top)) {
                        scope.launch { listState.animateScrollToItem(0) }
                    },
                shape = CircleShape,
                color = SleepTheme.surface,
                border = BorderStroke(2.dp, SleepTheme.primary)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        modifier = Modifier.size(IconSize.Default),
                        painter = painterResource(Res.drawable.ic_caret_up),
                        contentDescription = null,
                        tint = SleepTheme.primary
                    )
                }
            }
        }
    }
}

/**
 * 조항 목록을 세로로 훑어보고 눌러서 바로 이동하는 메뉴.
 *
 * 🎨 UI/UX 개편: "마이페이지 메뉴와 같은 스타일" — 조항마다 따로 떠 있던 Surface 카드를
 * 걷어내고, 마이페이지(SettingScreen.kt)와 똑같은 [SettingCard]/[SettingItem](같은
 * ui.setting 패키지라 import 없이 그대로 쓴다) 카드 1개 안에 세로로 쌓는다.
 */
@Composable
private fun QuickNavList(
    sections: List<LegalSection>,
    onSectionClick: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(Res.string.legal_quick_nav),
            modifier = Modifier.padding(bottom = 4.dp),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary
        )
        SettingCard(modifier = Modifier.fillMaxWidth()) {
            sections.forEachIndexed { index, section ->
                SettingItem(
                    title = "${section.number}. ${section.heading}",
                    onClick = { onSectionClick(index) },
                )
            }
        }
    }
}

/** 조항 하나. 예전에는 접었다 펴는 아코디언이었지만, 지금은 항상 펼쳐진 상태로 둔다. */
@Composable
private fun LegalSectionBlock(section: LegalSection) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = "${section.number}.",
                style = MaterialTheme.typography.body,
                color = SleepTheme.textPrimary
            )
            Spacer(Modifier.width(6.dp))
            Text(
                modifier = Modifier.weight(1f),
                text = section.heading,
                style = MaterialTheme.typography.body,
                color = SleepTheme.textPrimary
            )
        }

        LegalSectionBody(section)
    }
}

/** 조항 하나의 본문과 표를 그린다. */
@Composable
private fun LegalSectionBody(section: LegalSection) {
    val paragraphStyle = MaterialTheme.typography.body
    val noteStyle = MaterialTheme.typography.caption

    Column(
        modifier = Modifier.padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // 원문 순서를 담은 블록이 있으면(GitHub Pages 에서 받은 문서) 그 순서대로 그린다.
        if (section.blocks.isNotEmpty()) {
            section.blocks.forEach { block ->
                block.paragraph?.let { LegalRichText(text = it, style = paragraphStyle, color = SleepTheme.textSecondary) }
                if (block.bullets.isNotEmpty()) LegalBullets(block.bullets, paragraphStyle)
                if (block.tableRows.isNotEmpty()) LegalTable(block.tableRows, paragraphStyle, noteStyle)
            }
            section.callout?.let { LegalCallout(it) }
            return@Column
        }
        section.paragraphs.forEach { paragraph ->
            LegalRichText(
                text = paragraph,
                style = paragraphStyle,
                color = SleepTheme.textSecondary
            )
        }

        if (section.bullets.isNotEmpty()) LegalBullets(section.bullets, paragraphStyle)
        if (section.tableRows.isNotEmpty()) LegalTable(section.tableRows, paragraphStyle, noteStyle)
        section.callout?.let { LegalCallout(it) }
    }
}

/** 불릿 목록. 불릿을 고정폭 칸에 넣어, 문장이 두 줄 이상 넘어가도 들여쓰기가 맞는다. */
@Composable
private fun LegalBullets(bullets: List<String>, paragraphStyle: TextStyle) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        bullets.forEach { bullet ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "•",
                    modifier = Modifier.width(16.dp),
                    style = paragraphStyle,
                    color = SleepTheme.textSecondary
                )
                LegalRichText(
                    modifier = Modifier.weight(1f),
                    text = bullet,
                    style = paragraphStyle,
                    color = SleepTheme.textSecondary
                )
            }
        }
    }
}

/** 표. 휴대폰 폭에서 열을 나란히 두면 글자가 끊기므로 label → value → note 를 세로로 쌓는다. */
@Composable
private fun LegalTable(rows: List<LegalTableRow>, paragraphStyle: TextStyle, noteStyle: TextStyle) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = surface
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            rows.forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.caption,
                        color = SleepTheme.textPrimary
                    )
                    LegalRichText(
                        text = row.value,
                        style = paragraphStyle,
                        color = SleepTheme.textSecondary
                    )
                    // 3열 표의 마지막 열(수집 방법 / 이전 시기 및 보유 기간).
                    row.note?.let { note ->
                        LegalRichText(
                            text = note,
                            style = noteStyle,
                            color = SleepTheme.textSecondary
                        )
                    }
                }
            }
        }
    }
}

/** 강조 상자. */
@Composable
private fun LegalCallout(callout: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.surface
    ) {
        LegalRichText(
            text = callout,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary
        )
    }
}

/** 문서를 불러오지 못했을 때의 안내와 다시 시도 버튼. */
@Composable
private fun LegalErrorView(onRetry: () -> Unit, onBackClick: (() -> Unit)?) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(Res.string.legal_load_failed),
            style = MaterialTheme.typography.body,
            color = SleepTheme.textSecondary,
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = SleepTheme.primary, contentColor = SleepTheme.onPrimary),
        ) { Text(stringResource(Res.string.common_retry), style = MaterialTheme.typography.body) }
        if (onBackClick != null) {
            TextButton(onClick = onBackClick) {
                Text(stringResource(Res.string.common_back), style = MaterialTheme.typography.body, color = SleepTheme.textSecondary)
            }
        }
    }
}

/**
 * 약관 본문의 텍스트를 그릴 때, 구글 폼 링크 및 이메일 주소, 웹 URL을 자동으로 감지하여
 * Typography 폰트 크기를 유지한 채 밑줄과 하이퍼링크(LocalUriHandler) 연결을 추가한다.
 */
@Composable
private fun LegalRichText(
    text: String,
    style: TextStyle,
    color: Color = SleepTheme.textSecondary,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val primaryColor = SleepTheme.primary
    val annotatedString = remember(text, primaryColor) {
        buildLegalAnnotatedString(text, primaryColor)
    }

    val hasLinks = remember(annotatedString) {
        annotatedString.getStringAnnotations(0, annotatedString.length).isNotEmpty()
    }

    if (hasLinks) {
        ClickableText(
            text = annotatedString,
            style = style.copy(color = color),
            modifier = modifier,
            onClick = { offset ->
                annotatedString.getStringAnnotations(start = offset, end = offset).firstOrNull()?.let { annotation ->
                    when (annotation.tag) {
                        "URL" -> runCatching { uriHandler.openUri(annotation.item) }
                        "MAILTO" -> runCatching { uriHandler.openUri("mailto:${annotation.item}") }
                    }
                }
            }
        )
    } else {
        Text(
            text = text,
            style = style,
            color = color,
            modifier = modifier
        )
    }
}

private fun buildLegalAnnotatedString(text: String, linkColor: Color): AnnotatedString {
    return buildAnnotatedString {
        val markdownRegex = Regex("""\[([^]]+)\]\(([^)]+)\)""")
        val emailRegex = Regex("""[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}""")
        val urlRegex = Regex("""https?://[^\s)\]]+|(?:privacy\.kisa\.or\.kr|www\.kopico\.go\.kr)""")
        val googleFormPhrase = "솜니웨이브 계정 또는 데이터 삭제 요청 구글 폼 바로가기"
        val defaultGoogleFormUrl = "https://forms.gle/somniwave-account-delete"

        data class LinkMatch(val start: Int, val end: Int, val displayText: String, val target: String, val isMail: Boolean)
        val matches = mutableListOf<LinkMatch>()

        // 1. Markdown links: [displayText](url)
        markdownRegex.findAll(text).forEach { m ->
            val displayText = m.groupValues[1]
            val url = m.groupValues[2]
            matches.add(LinkMatch(m.range.first, m.range.last + 1, displayText, url, url.startsWith("mailto:")))
        }

        // 2. Emails
        emailRegex.findAll(text).forEach { m ->
            val start = m.range.first
            val end = m.range.last + 1
            if (matches.none { start >= it.start && end <= it.end }) {
                matches.add(LinkMatch(start, end, m.value, m.value, isMail = true))
            }
        }

        // 3. URLs & Domain names
        urlRegex.findAll(text).forEach { m ->
            val start = m.range.first
            val end = m.range.last + 1
            if (matches.none { start >= it.start && end <= it.end }) {
                val target = if (!m.value.startsWith("http")) "https://${m.value}" else m.value
                matches.add(LinkMatch(start, end, m.value, target, isMail = false))
            }
        }

        // 4. Google Forms phrase
        val phraseStart = text.indexOf(googleFormPhrase)
        if (phraseStart >= 0) {
            val phraseEnd = phraseStart + googleFormPhrase.length
            if (matches.none { phraseStart >= it.start && phraseEnd <= it.end }) {
                matches.add(LinkMatch(phraseStart, phraseEnd, googleFormPhrase, defaultGoogleFormUrl, isMail = false))
            }
        }

        val sortedMatches = matches.sortedBy { it.start }
        var pos = 0
        for (match in sortedMatches) {
            if (match.start < pos) continue
            if (match.start > pos) {
                append(text.substring(pos, match.start))
            }
            val startAnnot = length
            append(match.displayText)
            val endAnnot = length
            addStyle(
                style = SpanStyle(
                    color = linkColor,
                    textDecoration = TextDecoration.Underline,
                ),
                start = startAnnot,
                end = endAnnot,
            )
            addStringAnnotation(
                tag = if (match.isMail) "MAILTO" else "URL",
                annotation = match.target,
                start = startAnnot,
                end = endAnnot,
            )
            pos = match.end
        }
        if (pos < text.length) {
            append(text.substring(pos))
        }
    }
}