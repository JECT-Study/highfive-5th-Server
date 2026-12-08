package com.ject.highfive.auth.oidc;

// 검증을 통과한 소셜 ID 토큰에서 꺼낸 소셜 고유 ID(sub)
public record SocialUserInfo(String providerUserId) {}
