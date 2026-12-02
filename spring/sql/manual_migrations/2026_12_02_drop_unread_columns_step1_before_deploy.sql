-- 읽지 않는 컬럼 정리 1단계 — 새 서버 배포 "전에" 운영 DB에 적용한다.
--
-- UserEntity.emailVerified 를 지웠으므로 새 서버는 users 에 INSERT 할 때 email_verified 값을 넣지 않는다.
-- 이 컬럼은 NOT NULL 이고 DB 기본값이 없어서, 그대로 두면 신규 가입 INSERT 가 실패한다.
-- 먼저 NOT NULL 만 풀어 두면 옛 서버(값을 넣음)와 새 서버(값을 안 넣음) 둘 다 동작한다.
-- 컬럼 삭제는 배포가 끝난 뒤 2단계(step2_after_deploy)에서 한다.

ALTER TABLE users ALTER COLUMN email_verified DROP NOT NULL;
