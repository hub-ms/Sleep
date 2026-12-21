-- 탈퇴 계정 구독을 새 계정으로 넘길 수 있는 시각을 영구 보존한다.
-- 사용자 행이 물리 삭제되더라도 탈퇴 시각 + 31일 전에는 구매 토큰 승계를 허용하지 않는다.
ALTER TABLE subscriptions
    ADD COLUMN IF NOT EXISTS transfer_available_at TIMESTAMP NULL;

-- 이 컬럼을 추가하기 전에 사용자 행이 이미 물리 삭제된 레거시 구매는
-- 정확한 탈퇴 시각을 복원할 수 없다. 안전을 위해 마이그레이션 시점에서 1일 뒤에만 승계할 수 있게 한다.
UPDATE subscriptions s
SET transfer_available_at = CURRENT_TIMESTAMP + INTERVAL '1 day'
WHERE s.transfer_available_at IS NULL
  AND NOT EXISTS (SELECT 1 FROM users u WHERE u.user_id = s.user_id);
