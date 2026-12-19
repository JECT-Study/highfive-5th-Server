package com.ject.highfive.user.service;

// 저장할 애플 refresh token 암호문과, 그 토큰을 발급받은 번들 ID(client_id).
// 애플은 발급 때와 같은 client_id로만 폐기해 주므로 둘을 항상 함께 저장한다
public record EncryptedAppleToken(String refreshToken, String clientId) {

  @Override
  public String toString() {
    return "EncryptedAppleToken[refreshToken=[PROTECTED], clientId=" + clientId + "]";
  }
}
