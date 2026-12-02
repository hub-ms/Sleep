package com.soundsleeper.app.data.local.repository

import com.soundsleeper.app.data.remote.api.LegalApi
import com.soundsleeper.app.data.remote.legal.LegalPagesApi
import com.soundsleeper.app.domain.model.LegalDocument
import com.soundsleeper.app.domain.repository.LegalRepository
import com.soundsleeper.app.enum_.LegalType
import io.github.aakira.napier.Napier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

/**
 * [LegalRepository] 구현. 항상 **GitHub Pages 에 배포된 최신 원문**을 먼저 본다.
 *
 * 순서: GitHub Pages(원문 HTML) → 앱 서버(`/legal`, 번들과 같은 JSON) → 캐시·번들 중 더 최신.
 * 원격에서 받은 문서는 캐시에 남겨, 오프라인에서도 마지막으로 본 최신본을 보여 준다.
 */
class LegalRepositoryImpl(
    private val api: LegalApi,
    private val cache: LegalCache,
    private val bundled: BundledLegalSource,
    private val pagesApi: LegalPagesApi? = null,
) : LegalRepository {

    // HTML 파싱(정규식 다수)과 캐시 JSON 디코딩이 메인 스레드에서 돌면 로딩 스피너가 멈춰 보인다.
    override suspend fun load(type: LegalType): LegalDocument = withContext(Dispatchers.IO) {
        val remote = pagesApi?.let { fetch("pages") { it.getDocument(type) } }
            ?: fetch("server") { api.getDocument(type) }

        if (remote != null) {
            cache.save(type, remote)
            return@withContext remote
        }

        // 원격 실패 → 캐시와 번들 중 더 최신 버전을 사용 (version 은 yyyy-MM-dd)
        val cached = cache.load(type)
        val fallback = bundled.load(type)
        if (cached != null && cached.version >= fallback.version) cached else fallback
    }

    private suspend fun fetch(source: String, block: suspend () -> LegalDocument): LegalDocument? = try {
        withTimeoutOrNull(5.seconds) { block() }
    } catch (e: CancellationException) {
        throw e // 코루틴 취소는 삼키지 않는다
    } catch (e: Exception) {
        Napier.w("약관 원격 조회 실패($source): ${e::class.simpleName}")
        null // 네트워크/서버/파싱 오류
    }
}
