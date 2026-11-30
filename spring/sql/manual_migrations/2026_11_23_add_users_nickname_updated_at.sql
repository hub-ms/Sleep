-- 닉네임 변경 쿨다운(UserService.updateNickname, 30일)에 쓰는 마지막 변경 시각 컬럼.
--
-- UserEntity.nicknameUpdatedAt 가 추가됐는데 ddl-auto=validate 라서 이 컬럼이 없으면
-- 서버가 기동 시 스키마 검증에 실패한다. 새 서버 배포 "전에" 운영 DB에 수동으로 적용한다.
-- null 이면 가입 후 한 번도 바꾸지 않은 것으로 보고 바로 변경을 허용한다.

ALTER TABLE users ADD COLUMN IF NOT EXISTS nickname_updated_at TIMESTAMP NULL;
