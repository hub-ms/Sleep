-- 스토어 심사 계정 프리미엄 부여 (운영 데이터 작업, 스키마 변경 아님).
--
-- 예전 /auth/reviewer(이메일·비밀번호 백도어)를 없앴다. 이제 심사관은 일반 소셜 로그인
-- (/auth/social/google)으로 심사용 테스트 계정에 들어오고, 그 계정만 여기서 유료 구독 상태로 만든다.
--
-- SubscriptionService.findEntitledSubscription 은 subscriptions 에 status ACTIVE·만료 전인 행이 있으면
-- 프리미엄으로 본다. purchase_token 이 Play 에 없는 값이라 RTDN 이 이 행을 건드리지 않는다.
-- 만료일을 넣어 두어 심사 기간이 끝나면 저절로 권한이 풀린다(영구 프리미엄 방지).
--
-- 실행 순서
--   1. 심사용 Google 계정으로 앱에서 한 번 로그인해 users 행을 만든다.
--   2. psql -v reviewer_email='심사계정@gmail.com' -f 2026_12_01_grant_reviewer_premium.sql
--   3. 앱을 다시 열어 프리미엄 표시를 확인한다.

BEGIN;

INSERT INTO subscriptions
    (user_id, product_id, purchase_token, status, expiry_time, auto_renewing, updated_at)
-- order_id·start_time 은 2026-12-02 step2 에서 삭제된 컬럼이라 넣지 않는다.
SELECT user_id, 'somniwave_premium', 'manual-grant-store-reviewer',
       'ACTIVE', TIMESTAMP '2027-03-31 23:59:59', false, now()
FROM users
WHERE email = :'reviewer_email' AND is_deleted = false
ON CONFLICT (purchase_token) DO UPDATE
    SET status = 'ACTIVE', expiry_time = EXCLUDED.expiry_time, updated_at = now();

UPDATE users SET is_premium = true, updated_at = now()
WHERE email = :'reviewer_email' AND is_deleted = false;

-- 정확히 1행씩 바뀌었는지 확인하고 COMMIT. 0행이면 이메일 오타 또는 아직 로그인 전 → ROLLBACK.
SELECT u.user_id, u.email, u.is_premium, s.status, s.expiry_time
FROM users u JOIN subscriptions s ON s.user_id = u.user_id
WHERE s.purchase_token = 'manual-grant-store-reviewer';

COMMIT;

-- 회수할 때:
-- UPDATE subscriptions SET status = 'EXPIRED', updated_at = now() WHERE purchase_token = 'manual-grant-store-reviewer';
-- UPDATE users SET is_premium = false, updated_at = now() WHERE email = '<심사계정 이메일>';
