package com.soundsleeper.app.domain.repository

import com.soundsleeper.app.domain.model.LegalDocument
import com.soundsleeper.app.enum_.LegalType

/** 약관·개인정보처리방침 문서 저장소. 서버 → 캐시 → 앱 번들본 순서로 시도한다. */
interface LegalRepository {
    /** 요청한 종류의 문서. 서버가 안 되면 마지막 캐시를, 그것도 없으면 앱에 들어 있는 번들본을 돌려준다. */
    suspend fun load(type: LegalType): LegalDocument
}