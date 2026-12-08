-- 소셜 로그인 이메일을 수집·저장하지 않기로 해 user_social_accounts.email 컬럼을 제거한다 (JECT-256).
-- 기존에 저장된 이메일 값도 컬럼 삭제와 함께 제거된다.
ALTER TABLE user_social_accounts DROP COLUMN email;
