package com.soundsleeper.app.enum_

/**
 * 법적 고지 문서 종류.
 *
 * [path] 는 **서버 경로이자 번들 파일명이자 캐시 키**다
 * (`LegalApi` 의 `legal/${type.path}`, `BundledLegalSource` 의 `files/${type.path}.json`,
 * `LegalCache` 의 저장 키, 서버 `LegalService` 의 `legal/${type.path}.json`).
 * 하나라도 어긋나면 원격 조회·캐시·번들 로딩이 한꺼번에 깨지고, 서버는 404 가 아니라
 * 기동 실패로 터진다.
 *
 * 화면에 보이는 이름은 여기 두지 않는다 — 이 enum 은 `:spring` 도 함께 쓰는 공용 타입이라,
 * Compose Resources 를 끌어오면 서버 모듈이 UI 리소스에 의존하게 된다.
 * 표시 이름은 `LegalType.titleRes`(ui/setting/LegalDocumentScreen.kt) 확장에 있다.
 *
 * 원문은 GitHub Pages 에 공개돼 있다(스토어 등록용, soundsleeper.github.io → somniwave-official.com):
 * - https://somniwave-official.com/terms/
 * - https://somniwave-official.com/privacy/
 *
 * **앱은 이 페이지 원문을 먼저 읽는다**(`LegalPagesApi` → `LegalHtmlParser`). 그래서 Pages 를
 * 배포하면 앱도 바로 최신 문서를 보여 준다. 받지 못하면 서버 `/legal` → 캐시·번들 JSON 순으로
 * 물러난다. (예전 Notion 웹뷰는 미발행 주소에도 200 을 줘서 실패를 못 알아챘다. 지금은 시행일자나
 * 조항을 못 찾으면 파서가 예외를 던져 폴백으로 넘어간다.)
 *
 * ## 문서를 개정할 때
 * 1. GitHub Pages 원문을 고친다(시행일자 `<p class="meta">` 와 `<h2>제N조 (제목)</h2>` 형식을 지킨다).
 * 2. `shared/src/commonMain/composeResources/files/{terms,privacy}.json` 를 갱신한다.
 *    이 두 파일이 유일한 원본이고, 서버 쪽 `legal` 리소스는 빌드 때 여기서 복사된
 *    생성물이다(`spring/build.gradle.kts` 의 processResources).
 * 3. **`version` 을 반드시 올린다**(`yyyy-MM-dd`). `effectiveDate`·`updatedDate` 도 함께.
 *    `LegalRepositoryImpl` 이 `cached.version >= bundled.version` 으로 고르기 때문에,
 *    내용만 바꾸고 version 을 그대로 두면 이미 캐시를 가진 기기는 새 문서를 영영 못 본다.
 */
enum class LegalType(val path: String) {
    TERMS("terms"),
    PRIVACY("privacy");

    companion object {
        /**
         * URL 경로 조각("terms" 등)으로 문서 종류를 찾는다. 모르면 null.
         * 앱은 쓰지 않지만 spring 모듈의 LegalController 가 쓴다 — 지우면 서버 빌드가 깨진다.
         */
        fun fromPath(path: String): LegalType? = entries.firstOrNull { it.path == path }
    }
}
