package com.ject.highfive.global.exception;

import lombok.Getter;

// 이용이 제한된 회원이 로그인·토큰 재발급을 시도할 때 던진다 (403 AUTH_010 + 제한 안내 data)
@Getter
public class UserRestrictedException extends BusinessException {

  private final UserRestrictionInfo restrictionInfo;

  public UserRestrictedException(UserRestrictionInfo restrictionInfo) {
    super(AuthErrorCode.USER_RESTRICTED);
    this.restrictionInfo = restrictionInfo;
  }
}
