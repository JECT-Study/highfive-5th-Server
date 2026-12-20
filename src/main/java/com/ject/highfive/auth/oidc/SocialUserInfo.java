package com.ject.highfive.auth.oidc;

import java.util.List;

// 검증을 통과한 소셜 ID 토큰에서 꺼낸 소셜 고유 ID(sub)와 토큰을 발급받은 앱(aud)
public record SocialUserInfo(String providerUserId, List<String> audiences) {

  public SocialUserInfo {
    audiences = audiences == null ? List.of() : List.copyOf(audiences);
  }
}
