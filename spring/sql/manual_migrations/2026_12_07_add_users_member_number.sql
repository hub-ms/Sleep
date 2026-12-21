-- 회원번호(카카오톡 채널 CS 문의용 8자리 코드) 컬럼.
--
-- UserEntity.memberNumber 가 추가됐는데 ddl-auto=validate 라서 이 컬럼이 없으면 서버가 기동 시
-- 스키마 검증에 실패한다. 새 서버 배포 "전에" 운영 DB에 수동으로 적용한다.
-- 기존 사용자는 null 로 시작하고, 계정 정보를 처음 조회할 때(UserService.getUserInfo) 발급된다.
-- PostgreSQL 의 UNIQUE 는 null 을 여러 개 허용한다.

ALTER TABLE users ADD COLUMN IF NOT EXISTS member_number VARCHAR(8) NULL;
CREATE UNIQUE INDEX IF NOT EXISTS member_number_idx ON users (member_number);
