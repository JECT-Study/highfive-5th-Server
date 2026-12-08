package com.ject.highfive.notification.entity;

// 알림 페이지의 분류. DB에 저장하지 않고 알림 종류(NotificationType)에서 정해진다
public enum NotificationCategory {
  // 대표자 위임·계좌 주인 지정
  ROLE,
  // 공연 정보 수정·공지·댓글·일정·공연 초대
  CONCERT_NEWS,
  // 채팅 문의
  INQUIRY,
  // 티켓 취소·환불
  TICKET
}
