package com.ject.highfive.ticket.event;

// 주최 대표자가 계좌 주인을 바꿨다 (#44). 커밋 후 새 계좌 주인에게 알림을 보낸다
// (TicketNotificationListener)
public record AccountOwnerChangedEvent(Long concertId, Long newOwnerUserId, Long changedByUserId) {}
