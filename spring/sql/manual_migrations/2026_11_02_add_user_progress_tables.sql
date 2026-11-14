-- 레벨/XP/스트릭/데일리 미션 서버 동기화(ProgressService/ProgressController)에 필요한 테이블.
--
-- application.yml 의 spring.jpa.hibernate.ddl-auto 가 validate 로 고정돼 있고 이 저장소에는
-- Flyway/Liquibase 등 마이그레이션 도구가 없다. 즉 Hibernate 는 이 테이블을 자동으로
-- 만들어주지 않으므로, 아래 DDL을 운영 DB에 "배포 전" 수동으로 적용해야 한다.
--
-- 적용 전 user_entity 의 PK 컬럼명(users.user_id)과 일치하는지 확인할 것.

CREATE TABLE IF NOT EXISTS user_progress (
    user_id                      BIGINT PRIMARY KEY,
    highest_streak_ever_achieved INTEGER NOT NULL DEFAULT 0,
    updated_at                   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS user_mission_completions (
    id             BIGSERIAL PRIMARY KEY,
    user_id        BIGINT NOT NULL,
    mission_id     VARCHAR(50) NOT NULL,
    completed_date DATE NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_mission_completion UNIQUE (user_id, mission_id, completed_date)
);

CREATE INDEX IF NOT EXISTS idx_mission_completion_user_date
    ON user_mission_completions (user_id, completed_date);
