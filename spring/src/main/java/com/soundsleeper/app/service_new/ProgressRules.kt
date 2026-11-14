package com.soundsleeper.app.service_new

/**
 * 밤하늘 별자리 상수 — shared 모듈은 서버에서 임포트하지 않는 컨벤션이라(엔티티와 동일한 이유:
 * entity_new/UserEntity.kt 상단 주석 참고) 값만 그대로 복제했다.
 *
 * shared/src/commonMain/kotlin/com/soundsleeper/app/domain/model/ProgressRules.kt 와
 * 반드시 같은 값으로 유지해야 한다 — 클라이언트가 소스오브트루스이고 여기는 서버용 포팅이다.
 * 별자리 모양(카탈로그)은 전적으로 UI 관심사라 서버는 "총 별 개수"만 계산하고 포팅하지 않는다.
 */
object ProgressRules {
    const val STARS_PER_TRACKED_NIGHT = 1
}
