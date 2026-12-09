package com.ject.highfive.global.security;

// 서명·만료가 맞는 토큰이라도 회원이 지금 로그인할 수 있는 상태인지 확인한다.
// 탈퇴·미존재 회원(401 AUTH_004)과 이용 제한 회원(403 AUTH_010)을 함께 판별한다
@FunctionalInterface
public interface LoginUserChecker {

  LoginCheckResult check(Long userId);
}
