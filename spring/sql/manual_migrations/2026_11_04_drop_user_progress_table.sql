-- XP/레벨을 밤하늘 별자리로 교체하면서 user_progress 테이블(highest_streak_ever_achieved)이
-- 더 이상 쓰이지 않게 됐다. 별 개수는 sleep_sessions/user_mission_completions에서 매 요청마다
-- 재계산하므로(ProgressService 참고) 별도로 영속화할 상태가 없다.
--
-- 2026_11_02_add_user_progress_tables.sql 과 마찬가지로 Hibernate ddl-auto=validate 라
-- 자동으로 적용되지 않는다 — 운영 DB에 배포 전 수동으로 적용할 것. user_mission_completions
-- 테이블은 미션 별 집계에 계속 쓰이므로 건드리지 않는다.

DROP TABLE IF EXISTS user_progress;
