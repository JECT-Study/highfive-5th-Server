package com.ject.highfive.global.security.jwt;

// 리프레시 토큰에서 읽은 값. sessionId는 로그인할 때 만들고 재발급해도 바뀌지 않는다.
// 세션 ID를 넣기 전에 발급한 토큰이면 null
public record RefreshTokenClaims(Long userId, String sessionId) {}
