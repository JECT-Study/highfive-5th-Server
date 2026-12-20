package com.ject.highfive.auth.apple;

// 애플에서 받은 refresh token 원문과 발급에 쓴 번들 ID(client_id). 원문은 로그에 남지 않게 가린다
public record AppleRefreshToken(String value, String clientId) {

  @Override
  public String toString() {
    return "AppleRefreshToken[value=[PROTECTED], clientId=" + clientId + "]";
  }
}
