package com.ject.highfive.user.service;

import com.ject.highfive.global.security.LoginCheckResult;
import com.ject.highfive.global.security.LoginUserChecker;
import com.ject.highfive.user.entity.UserRestriction;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.repository.UserRestrictionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// 인증 필터·로그인·토큰 재발급에서 회원의 로그인 가능 여부를 확인한다.
// 탈퇴·미존재 회원이면 UNAVAILABLE(AUTH_004), 활성 이용 제한이 있으면 RESTRICTED(AUTH_010).
// 가입 중(PENDING)은 아직 막지 않는다
@Component
@RequiredArgsConstructor
public class UserLoginStatusChecker implements LoginUserChecker {

  private final UserRepository userRepository;
  private final UserRestrictionRepository userRestrictionRepository;
  private final Clock clock;

  @Override
  @Transactional(readOnly = true)
  public LoginCheckResult check(Long userId) {
    if (!userRepository.existsByIdAndStatusNot(userId, UserStatus.WITHDRAWN)) {
      return LoginCheckResult.unavailable();
    }
    return userRestrictionRepository
        .findTopActiveByUserId(userId, LocalDateTime.now(clock))
        .map(UserRestriction::toInfo)
        .map(LoginCheckResult::restricted)
        .orElseGet(LoginCheckResult::allowed);
  }
}
