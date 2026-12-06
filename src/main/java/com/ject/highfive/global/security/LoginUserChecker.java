package com.ject.highfive.global.security;

// 서명·만료가 맞는 액세스 토큰이라도 회원이 지금 로그인할 수 있는 상태인지 확인한다.
// 탈퇴한 회원의 남은 액세스 토큰(최대 30분)을 막는 데 쓴다
@FunctionalInterface
public interface LoginUserChecker {

  boolean canLogin(Long userId);
}
