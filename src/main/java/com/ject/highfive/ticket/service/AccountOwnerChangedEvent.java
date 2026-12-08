package com.ject.highfive.ticket.service;

// 계좌 주인이 다른 사람으로 바뀌었다는 이벤트 (#44). 받는 쪽은 커밋된 뒤 처리한다.
// 구독자: 지정된 사람에게 ACCOUNT_OWNER_ASSIGNED 알림(NotificationEventListener)
public record AccountOwnerChangedEvent(Long concertId, Long newOwnerUserId, Long changedByUserId) {}
