package com.ject.highfive.notification.entity;

import com.ject.highfive.user.entity.User;

// 알림 종류별로 푸시를 막는 계정 설정 토글 (users.push_*_enabled). 토글은 푸시만 막고 알림 페이지에는 쌓인다
public enum PushToggle {
  CHAT,
  INVITE,
  CONCERT,
  TICKET,
  // 푸시를 보내지 않는 알림 (알림 페이지에만)
  NONE;

  public boolean isEnabledFor(User user) {
    return switch (this) {
      case CHAT -> user.isPushChatEnabled();
      case INVITE -> user.isPushInviteEnabled();
      case CONCERT -> user.isPushConcertEnabled();
      case TICKET -> user.isPushTicketEnabled();
      case NONE -> false;
    };
  }
}
