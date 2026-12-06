package com.ject.highfive.user.service;

import com.ject.highfive.global.security.LoginUserChecker;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 인증 필터가 요청마다 부른다. 탈퇴했거나 없는 회원이면 false. 가입 중(PENDING)은 아직 막지 않는다
@Component
@RequiredArgsConstructor
public class UserLoginStatusChecker implements LoginUserChecker {

  private final UserRepository userRepository;

  @Override
  public boolean canLogin(Long userId) {
    return userRepository.existsByIdAndStatusNot(userId, UserStatus.WITHDRAWN);
  }
}
