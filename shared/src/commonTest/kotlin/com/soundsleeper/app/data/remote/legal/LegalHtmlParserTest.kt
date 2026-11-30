package com.soundsleeper.app.data.remote.legal

import com.soundsleeper.app.enum_.LegalType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LegalHtmlParserTest {

    private val html = """
        <!DOCTYPE html><html><head><style>h2 { color: red; }</style></head>
        <body>
        <header><div><h1>개인정보처리방침</h1>
        <p class="meta">서비스명: 솜니웨이브 · 시행일자: 2026년 11월 27일</p></div></header>
        <p>머리말 문단입니다.</p>
        <nav class="toc"><a href="#p1">제1조 목적</a></nav>
        <h2 id="p1">제1조 (개인정보의 처리 목적)</h2>
        <p>① 다음 목적으로 처리합니다.</p>
        <ol>
            <li><strong>회원가입:</strong> 회원 식별</li>
            <li>서비스 &amp; 결제</li>
        </ol>
        <p>② 둘째 문단<br>
        다음 줄</p>
        <h2 id="p2">제2조 (수집 항목)</h2>
        <table><thead><tr><th>구분</th><th>항목</th><th>목적</th></tr></thead>
        <tbody><tr><td><strong>소셜</strong></td><td>UID, 이메일</td><td>회원 식별</td></tr></tbody></table>
        <div class="footer-company"><p><strong>상호명:</strong> 솜니웨이브<br>
        <strong>이메일:</strong> contact@example.com</p></div>
        </body></html>
    """.trimIndent()

    @Test
    fun `시행일로 버전을 만들고 조항과 머리말을 순서대로 읽는다`() {
        val doc = LegalHtmlParser.parse(LegalType.PRIVACY, html)
        assertEquals("privacy", doc.type)
        assertEquals("2026-11-27", doc.version)
        assertEquals("2026년 11월 27일", doc.effectiveDate)

        assertEquals(listOf(1, 2), doc.sections.map { it.number })
        assertEquals(listOf("머리말 문단입니다."), doc.intro)

        val first = doc.sections[0]
        assertEquals("개인정보의 처리 목적", first.heading)
        // 문단 → 목록 → 문단 순서가 블록에 그대로 남는다.
        assertEquals("① 다음 목적으로 처리합니다.", first.blocks[0].paragraph)
        assertEquals(listOf("회원가입: 회원 식별", "서비스 & 결제"), first.blocks[1].bullets)
        assertEquals("② 둘째 문단\n다음 줄", first.blocks[2].paragraph)
    }

    @Test
    fun `표는 머리글을 건너뛰고 세 칸을 label value note 로 옮긴다`() {
        val rows = LegalHtmlParser.parse(LegalType.PRIVACY, html).sections[1].tableRows
        assertEquals(1, rows.size)
        assertEquals("소셜", rows[0].label)
        assertEquals("UID, 이메일", rows[0].value)
        assertEquals("회원 식별", rows[0].note)
    }

    @Test
    fun `맺음말은 줄바꿈을 살리고 목차와 스타일은 버린다`() {
        val doc = LegalHtmlParser.parse(LegalType.PRIVACY, html)
        assertEquals("상호명: 솜니웨이브\n이메일: contact@example.com", doc.footerNote)
        assertTrue(doc.sections.none { s -> s.paragraphs.any { "color" in it || "제1조 목적" == it } })
    }

    @Test
    fun `조항 제목 형식이 달라도 번호와 원문을 지킨다`() {
        assertEquals(3 to "약관의 효력 및 변경", LegalHtmlParser.parseHeading("제3조 (약관의 효력 및 변경)", 9))
        assertEquals(9 to "부칙", LegalHtmlParser.parseHeading("부칙", 9))
    }

    @Test
    fun `시행일이나 조항이 없으면 예외`() {
        assertFailsWith<IllegalArgumentException> { LegalHtmlParser.parse(LegalType.TERMS, "<html><body>404</body></html>") }
        assertFailsWith<IllegalArgumentException> {
            LegalHtmlParser.parse(LegalType.TERMS, "<p class=\"meta\">시행일자: 2026년 1월 2일</p>")
        }
    }
}
