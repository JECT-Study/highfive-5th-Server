package com.ject.highfive.global.security;

import com.ject.highfive.global.exception.UserRestrictionInfo;

// 인증 필터·로그인·토큰 재발급에서 회원의 로그인 가능 여부를 판단한 결과
public record LoginCheckResult(Status status, UserRestrictionInfo restrictionInfo) {

  public enum Status {
    ALLOWED,
    // 탈퇴(WITHDRAWN)했거나 존재하지 않는 회원 → 401 AUTH_004
    UNAVAILABLE,
    // 이용 제한 중인 회원 → 403 AUTH_010 + data
    RESTRICTED
  }

  public static LoginCheckResult allowed() {
    return new LoginCheckResult(Status.ALLOWED, null);
  }

  public static LoginCheckResult unavailable() {
    return new LoginCheckResult(Status.UNAVAILABLE, null);
  }

  public static LoginCheckResult restricted(UserRestrictionInfo restrictionInfo) {
    return new LoginCheckResult(Status.RESTRICTED, restrictionInfo);
  }

  public boolean isAllowed() {
    return status == Status.ALLOWED;
  }

  public boolean isUnavailable() {
    return status == Status.UNAVAILABLE;
  }

  public boolean isRestricted() {
    return status == Status.RESTRICTED;
  }
}
