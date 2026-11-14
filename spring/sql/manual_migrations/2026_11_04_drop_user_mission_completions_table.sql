-- 데일리 미션 기능을 전부 제거하면서 user_mission_completions 테이블이 더 이상 쓰이지
-- 않게 됐다. 별 개수는 이제 sleep_sessions(연속 수면 측정 기록)에서만 계산한다
-- (ProgressService 참고).
--
-- 2026_11_02_add_user_progress_tables.sql 과 마찬가지로 Hibernate ddl-auto=validate 라
-- 자동으로 적용되지 않는다 — 운영 DB에 배포 전 수동으로 적용할 것.

DROP TABLE IF EXISTS user_mission_completions;
