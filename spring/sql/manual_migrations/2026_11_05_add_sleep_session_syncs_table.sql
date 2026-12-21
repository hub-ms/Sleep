-- 클라이언트(SleepSessionApi.saveSession → POST /sleep/session, SleepSessionSyncController)가
-- 로컬에 이미 완성된 수면 리포트를 백업하는 테이블.
--
-- application.yml 의 spring.jpa.hibernate.ddl-auto 가 validate 로 고정돼 있고 이 저장소에는
-- Flyway/Liquibase 등 마이그레이션 도구가 없다. 즉 Hibernate 는 이 테이블을 자동으로
-- 만들어주지 않으므로, 아래 DDL을 운영 DB에 "배포 전" 수동으로 적용해야 한다.
--
-- 적용 전 user_entity 의 PK 컬럼명(users.user_id)과 일치하는지 확인할 것.

CREATE TABLE IF NOT EXISTS sleep_session_syncs (
    id            BIGSERIAL PRIMARY KEY,
    user_id       BIGINT NOT NULL,
    session_id    VARCHAR(100) NOT NULL,
    date_text     VARCHAR(20),
    updated_at    BIGINT NOT NULL,
    payload_json  TEXT NOT NULL,
    synced_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_sleep_session_sync_user_session UNIQUE (user_id, session_id)
);

CREATE INDEX IF NOT EXISTS idx_sleep_session_sync_user
    ON sleep_session_syncs (user_id);
