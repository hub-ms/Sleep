-- Play 구매 승인(acknowledge) 실패 항목을 앱/서버 재시작 후에도 재시도하기 위한 상태.
-- 운영 적용 전 DB 백업 후 실행한다.
ALTER TABLE subscriptions
    ADD COLUMN IF NOT EXISTS acknowledgement_pending BOOLEAN NOT NULL DEFAULT FALSE;
