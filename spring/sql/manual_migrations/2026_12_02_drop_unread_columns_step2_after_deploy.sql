-- 읽지 않는 컬럼 정리 2단계 — 새 서버 배포가 끝나고 옛 인스턴스가 모두 내려간 "뒤에" 적용한다.
--
-- 쓰기만 하고 아무 데서도 읽지 않던 컬럼이다. 엔티티에서는 이미 뺐다(ddl-auto=validate 는
-- 엔티티에 있는 컬럼만 확인하므로 컬럼이 남아 있어도 새 서버는 기동된다).
--   subscriptions.order_id / start_time / latest_notification_type
--   users.email_verified
-- 감사용으로 남기고 싶으면 이 단계는 건너뛰어도 된다(1단계만으로 서버는 정상 동작한다).

ALTER TABLE subscriptions
    DROP COLUMN IF EXISTS order_id,
    DROP COLUMN IF EXISTS start_time,
    DROP COLUMN IF EXISTS latest_notification_type;

ALTER TABLE users DROP COLUMN IF EXISTS email_verified;
