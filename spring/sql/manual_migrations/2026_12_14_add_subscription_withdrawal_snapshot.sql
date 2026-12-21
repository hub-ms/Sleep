-- 탈퇴 시점의 구독 유효기간을 보존하여, 탈퇴 후 30일이 지나 새 계정에서 구매 복원할 때
-- 탈퇴 시 30일을 초과해 잔여 기간이 있던 구독만 이전할 수 있도록 한다.
ALTER TABLE subscriptions ADD COLUMN IF NOT EXISTS withdrawn_at TIMESTAMP NULL;
ALTER TABLE subscriptions ADD COLUMN IF NOT EXISTS withdrawal_expiry_time TIMESTAMP NULL;
