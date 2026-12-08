package com.ject.highfive.auth.apple;

import org.springframework.boot.context.properties.ConfigurationProperties;

// 애플 로그인 토큰 교환(/auth/token)·탈퇴 시 토큰 폐기(/auth/revoke) 설정 (JECT-301).
// 키 값이 비어 있으면(로컬·애플 콘솔 키 등록 전 dev) 교환과 폐기를 건너뛴다
@ConfigurationProperties("apple.oauth")
public record AppleOauthProperties(
    String clientId,
    String teamId,
    String keyId,
    String privateKeyBase64,
    String tokenEncryptionKey,
    String tokenUrl,
    String revokeUrl) {

  private static final String DEFAULT_TOKEN_URL = "https://appleid.apple.com/auth/token";
  private static final String DEFAULT_REVOKE_URL = "https://appleid.apple.com/auth/revoke";

  public boolean hasApiCredentials() {
    return isPresent(clientId)
        && isPresent(teamId)
        && isPresent(keyId)
        && isPresent(privateKeyBase64);
  }

  public boolean hasAnyApiCredential() {
    return isPresent(clientId)
        || isPresent(teamId)
        || isPresent(keyId)
        || isPresent(privateKeyBase64);
  }

  public boolean hasEncryptionKey() {
    return isPresent(tokenEncryptionKey);
  }

  public String tokenUrlOrDefault() {
    return isPresent(tokenUrl) ? tokenUrl.strip() : DEFAULT_TOKEN_URL;
  }

  public String revokeUrlOrDefault() {
    return isPresent(revokeUrl) ? revokeUrl.strip() : DEFAULT_REVOKE_URL;
  }

  private static boolean isPresent(String value) {
    return value != null && !value.isBlank();
  }
}
