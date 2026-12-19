-- 애플 refresh token을 발급받은 번들 ID(client_id). 폐기할 때 발급 때와 같은 값이 필요하다 (JECT-336).
-- 이 컬럼이 생기기 전에 저장한 토큰은 NULL이며, 설정의 첫 번째 번들 ID로 폐기한다.
ALTER TABLE user_social_accounts ADD COLUMN apple_client_id varchar(255);
