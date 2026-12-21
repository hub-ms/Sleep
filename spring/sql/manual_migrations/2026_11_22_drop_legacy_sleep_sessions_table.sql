-- 구 sleep_sessions 테이블은 더 이상 읽거나 쓰지 않는다.
-- 서버의 수면 기록은 sleep_session_syncs(SleepSessionSyncEntity) 하나로 통일됐고,
-- 해당 JPA 엔티티(SleepSessionEntity)도 코드에서 삭제됐다.
-- ddl-auto=validate 는 엔티티가 없는 테이블을 검사하지 않으므로 이 스크립트는 선택 사항이다.
-- 백업을 확인한 뒤 운영 DB에 수동으로 적용한다.

DROP TABLE IF EXISTS sleep_sessions;
