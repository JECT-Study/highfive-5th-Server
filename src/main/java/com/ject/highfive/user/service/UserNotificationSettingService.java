package com.ject.highfive.user.service;

import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.user.dto.NotificationSettingRequest;
import com.ject.highfive.user.dto.NotificationSettingResponse;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.exception.UserErrorCode;
import com.ject.highfive.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 계정 설정의 푸시 알림 토글 4개 (users.push_*_enabled).
// 탈퇴했거나 없는 회원은 인증 필터가 먼저 AUTH_004로 막는다. 여기의 USER_005는 그 사이에 탈퇴한 경우만
@Service
@RequiredArgsConstructor
public class UserNotificationSettingService {

  private final UserRepository userRepository;

  @Transactional(readOnly = true)
  public NotificationSettingResponse get(Long userId) {
    return NotificationSettingResponse.from(findUser(userId));
  }

  // 4개를 통째로 덮어쓴다. 같은 회원이 동시에 저장하면 나중에 끝난 요청이 남는다
  @Transactional
  public NotificationSettingResponse update(Long userId, NotificationSettingRequest request) {
    User user = findUser(userId);
    user.updateNotificationSettings(
        request.chatEnabled(),
        request.inviteEnabled(),
        request.concertEnabled(),
        request.ticketEnabled());
    return NotificationSettingResponse.from(user);
  }

  private User findUser(Long userId) {
    return userRepository
        .findById(userId)
        .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
  }
}
