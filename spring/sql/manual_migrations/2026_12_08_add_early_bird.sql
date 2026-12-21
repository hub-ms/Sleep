-- 24시간 얼리버드 가격 정책(EarlyBirdService).
--
-- ddl-auto=validate 라서 새 서버 배포 "전에" 운영 DB에 수동으로 적용한다.
-- - early_bird_devices: 기기별 창 시작 시각. 한 번 들어간 행은 바꾸지 않는다(재설치·재가입으로 창이 다시 열리지 않게).
-- - users.early_bird_started_at: 가입 때 정해지는 창 시작 시각. 기존 가입자는 null(대상 아님).
-- - subscriptions.offer_id / early_bird_violation: 어떤 오퍼로 결제했는지, 창이 끝난 뒤 얼리버드로 결제됐는지.

CREATE TABLE IF NOT EXISTS early_bird_devices (
    device_hash   VARCHAR(64) PRIMARY KEY,
    first_seen_at TIMESTAMP   NOT NULL
);

ALTER TABLE users ADD COLUMN IF NOT EXISTS early_bird_started_at TIMESTAMP NULL;

ALTER TABLE subscriptions ADD COLUMN IF NOT EXISTS offer_id VARCHAR(64) NULL;
ALTER TABLE subscriptions ADD COLUMN IF NOT EXISTS early_bird_violation BOOLEAN NOT NULL DEFAULT FALSE;
