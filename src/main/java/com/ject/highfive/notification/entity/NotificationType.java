package com.ject.highfive.notification.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 알림 종류, 알림 페이지 분류, 푸시를 막는 토글. 상수를 추가·변경하면 notifications.type enum 마이그레이션이 필요하다
@Getter
@RequiredArgsConstructor
public enum NotificationType {
  // 역할 알림은 4개 중 가장 가까운 "초대와 합류" 토글을 따른다
  LEADER_DELEGATED(NotificationCategory.ROLE, PushToggle.INVITE),
  ACCOUNT_OWNER_ASSIGNED(NotificationCategory.ROLE, PushToggle.INVITE),
  CONCERT_INFO_UPDATED(NotificationCategory.CONCERT_NEWS, PushToggle.CONCERT),
  CONCERT_DELETED(NotificationCategory.CONCERT_NEWS, PushToggle.CONCERT),
  // 공연 주요 정보가 바뀌어 신청자에게 다시 알려 달라는 안내
  NOTIFY_APPLICANTS_REMINDER(NotificationCategory.CONCERT_NEWS, PushToggle.CONCERT),
  NOTICE_POSTED(NotificationCategory.CONCERT_NEWS, PushToggle.CONCERT),
  // 댓글마다 푸시가 울리지 않게 알림 페이지에만 쌓는다
  COMMENT_POSTED(NotificationCategory.CONCERT_NEWS, PushToggle.NONE),
  SCHEDULE_CREATED(NotificationCategory.CONCERT_NEWS, PushToggle.CONCERT),
  CONCERT_INVITED(NotificationCategory.CONCERT_NEWS, PushToggle.INVITE),
  // 주최 대표자가 우리 팀을 공연에서 뺐다는 안내
  CONCERT_TEAM_REMOVED(NotificationCategory.CONCERT_NEWS, PushToggle.CONCERT),
  // 문의는 채팅방에서 오가므로 채팅 토글을 따른다
  INQUIRY_RECEIVED(NotificationCategory.INQUIRY, PushToggle.CHAT),
  TICKET_CANCELED(NotificationCategory.TICKET, PushToggle.TICKET),
  REFUND_REQUESTED(NotificationCategory.TICKET, PushToggle.TICKET);

  private final NotificationCategory category;
  private final PushToggle pushToggle;
}
