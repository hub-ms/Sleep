package com.somniwave.app.data.remote.legal

import com.somniwave.app.domain.model.LegalBlock
import com.somniwave.app.domain.model.LegalDocument
import com.somniwave.app.domain.model.LegalSection
import com.somniwave.app.domain.model.LegalTableRow
import com.somniwave.app.enum_.LegalType

/**
 * GitHub Pages 에 배포된 약관·개인정보처리방침 HTML 을 [LegalDocument] 로 바꾼다.
 *
 * 우리가 직접 쓰는 단순한 마크업만 다룬다(범용 HTML 파서가 아니다):
 * - `<p class="meta">… 시행일자: 2026년 11월 27일</p>` → 버전·시행일
 * - `<h2>제N조 (제목)</h2>` 하나가 조항 하나. 첫 `<h2>` 앞의 본문 문단은 [LegalDocument.intro] 가 된다.
 * - 조항 안의 `<p>`·`<ol>/<ul>`·`<table>` 을 **원문 순서대로** [LegalBlock] 으로 담는다.
 * - `<div class="footer-company">` → 맺음말([LegalDocument.footerNote]).
 * - 목차(`<nav>`)·`<header>`·`<style>` 은 버린다.
 *
 * 시행일이나 조항을 하나도 못 찾으면 [IllegalArgumentException] — 페이지 구조가 바뀌었거나
 * 엉뚱한 페이지(오류 페이지 등)를 받은 것이므로 저장소가 캐시·번들로 물러나게 한다.
 */
object LegalHtmlParser {

    fun parse(type: LegalType, html: String): LegalDocument {
        val effective = META.find(html)?.groupValues?.get(1)?.let { DATE.find(it) }
            ?: DATE_FALLBACK.find(html)
            ?: throw IllegalArgumentException("시행일자를 찾지 못했습니다")
        val (year, month, day) = effective.destructured
        val effectiveDate = "${year}년 ${month.toInt()}월 ${day.toInt()}일"
        val version = "$year-${month.padStart(2, '0')}-${day.padStart(2, '0')}"

        val footer = FOOTER.find(html)?.groupValues?.get(1)?.let { cleanText(it) }.orEmpty()
        val body = html
            .substringAfter("<body", html)
            .let { HEADER.replace(it, "") }
            .let { NAV.replace(it, "") }
            .let { STYLE.replace(it, "") }
            .let { SCRIPT.replace(it, "") }
            .let { FOOTER.replace(it, "") }

        val headings = H2.findAll(body).toList()
        if (headings.isEmpty()) throw IllegalArgumentException("조항을 찾지 못했습니다")

        val intro = parseBlocks(body.substring(0, headings.first().range.first))
            .flatMap { block -> listOfNotNull(block.paragraph) + block.bullets }
        val sections = buildList {
            headings.forEachIndexed { index, match ->
                val end = headings.getOrNull(index + 1)?.range?.first ?: body.length
                val (number, heading) = parseHeading(cleanText(match.groupValues[1]), fallbackNumber = index + 1)
                add(section(number, heading, parseBlocks(body.substring(match.range.last + 1, end))))
            }
        }
        return LegalDocument(
            type = type.path,
            version = version,
            effectiveDate = effectiveDate,
            updatedDate = effectiveDate,
            footerNote = footer,
            sections = sections,
            intro = intro,
        )
    }

    /** 블록 목록과 함께, 예전 화면(블록을 모르는 버전)도 읽을 수 있게 평평한 필드도 채운다. */
    private fun section(number: Int, heading: String, blocks: List<LegalBlock>) = LegalSection(
        number = number,
        heading = heading,
        paragraphs = blocks.mapNotNull { it.paragraph },
        bullets = blocks.flatMap { it.bullets },
        tableRows = blocks.flatMap { it.tableRows },
        blocks = blocks,
    )

    /** "제3조 (약관의 효력 및 변경)" → (3, "약관의 효력 및 변경"). 형식이 다르면 순번과 원문 그대로. */
    internal fun parseHeading(text: String, fallbackNumber: Int): Pair<Int, String> {
        val match = ARTICLE.find(text) ?: return fallbackNumber to text
        val number = match.groupValues[1].toInt()
        val rest = text.substring(match.range.last + 1).trim()
        val heading = PARENS.matchEntire(rest)?.groupValues?.get(1)?.trim() ?: rest
        return number to heading.ifBlank { text }
    }

    private fun parseBlocks(fragment: String): List<LegalBlock> =
        BLOCK.findAll(fragment).mapNotNull { m ->
            val tag = m.groupValues[1].lowercase()
            val inner = m.groupValues[2]
            when (tag) {
                "p" -> cleanText(inner).takeIf { it.isNotBlank() }?.let { LegalBlock(paragraph = it) }
                "ol", "ul" -> LI.findAll(inner).map { cleanText(it.groupValues[1]) }
                    .filter { it.isNotBlank() }.toList()
                    .takeIf { it.isNotEmpty() }?.let { LegalBlock(bullets = it) }
                "table" -> parseTable(inner).takeIf { it.isNotEmpty() }?.let { LegalBlock(tableRows = it) }
                else -> null
            }
        }.toList()

    /** 머리글(`<th>`) 줄은 건너뛰고 칸을 label / value / note 로 옮긴다. */
    private fun parseTable(inner: String): List<LegalTableRow> =
        TR.findAll(inner).mapNotNull { row ->
            val cells = TD.findAll(row.groupValues[1]).map { cleanText(it.groupValues[1]) }.toList()
            if (cells.size < 2) return@mapNotNull null
            LegalTableRow(label = cells[0], value = cells[1], note = cells.getOrNull(2)?.takeIf { it.isNotBlank() })
        }.toList()

    /** 태그 및 인라인 스타일을 걷어내고 `<br>` 은 줄바꿈으로, 엔티티는 글자로 바꾼다. Typography 폰트 규격만 사용하도록 순수 텍스트 추출. */
    internal fun cleanText(fragment: String): String =
        fragment
            // 원문 소스의 줄바꿈은 보기용일 뿐이라 공백으로 펴고, <br> 만 실제 줄바꿈으로 본다.
            .replace(SOURCE_NEWLINE, " ")
            .replace(BR, "\n")
            .replace(TAG, "")
            .let(::decodeEntities)
            .lines()
            .map { it.replace(SPACES, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")

    private fun decodeEntities(text: String): String =
        NUMERIC_ENTITY.replace(text) { m ->
            val raw = m.groupValues[1]
            val code = if (raw.startsWith("x", ignoreCase = true)) raw.drop(1).toIntOrNull(16) else raw.toIntOrNull()
            code?.let { codePointToString(it) } ?: m.value
        }
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&middot;", "·")
            .replace("&amp;", "&")

    private fun codePointToString(code: Int): String =
        if (code <= 0xFFFF) code.toChar().toString()
        else {
            val v = code - 0x10000
            charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
        }

    private val OPTS = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    private val META = Regex("""<p[^>]*class="[^"]*meta[^"]*"[^>]*>(.*?)</p>""", OPTS)
    private val DATE = Regex("""(\d{4})\s*년\s*(\d{1,2})\s*월\s*(\d{1,2})\s*일""")
    private val DATE_FALLBACK = Regex("""시행일자\s*[:：]?\s*(\d{4})\s*년\s*(\d{1,2})\s*월\s*(\d{1,2})\s*일""")
    private val HEADER = Regex("""<header\b.*?</header>""", OPTS)
    private val NAV = Regex("""<nav\b.*?</nav>""", OPTS)
    private val STYLE = Regex("""<style\b.*?</style>""", OPTS)
    private val SCRIPT = Regex("""<script\b.*?</script>""", OPTS)
    private val FOOTER = Regex("""<div[^>]*class="[^"]*footer-company[^"]*"[^>]*>(.*?)</div>""", OPTS)
    private val H2 = Regex("""<h2[^>]*>(.*?)</h2>""", OPTS)
    private val BLOCK = Regex("""<(p|ol|ul|table)\b[^>]*>(.*?)</\1>""", OPTS)
    private val LI = Regex("""<li\b[^>]*>(.*?)</li>""", OPTS)
    private val TR = Regex("""<tr\b[^>]*>(.*?)</tr>""", OPTS)
    private val TD = Regex("""<td\b[^>]*>(.*?)</td>""", OPTS)
    private val BR = Regex("""<br\s*/?>\s*""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("""<[^>]+>""")
    private val SOURCE_NEWLINE = Regex("""\s*\n\s*""")
    private val SPACES = Regex("""[ \t\r ]+""")
    private val NUMERIC_ENTITY = Regex("""&#(x?[0-9a-fA-F]+);""")
    private val ARTICLE = Regex("""제\s*(\d+)\s*조""")
    private val PARENS = Regex("""\((.*)\)""")
}
