-- 애플 로그인 회원의 탈퇴 시 토큰 폐기(revoke)를 위해 암호화된 애플 refresh token을 저장한다 (JECT-301).
ALTER TABLE user_social_accounts ADD COLUMN apple_refresh_token varchar(1000);
