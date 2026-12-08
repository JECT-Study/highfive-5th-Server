package com.ject.highfive.booking.service;

import com.ject.highfive.booking.entity.BookingCancelState;

// 관객이 티켓 신청을 취소했다는 이벤트 (#42). 받는 쪽은 커밋된 뒤 처리한다.
// cancelState가 REFUND_NEEDED면 입금 후 취소(환불 필요), 그 밖에는 입금 전·무료 취소다.
// 구독자: 주최 대표자·계좌 주인에게 TICKET_CANCELED / REFUND_REQUESTED 알림(NotificationEventListener)
public record BookingCanceledEvent(
    Long bookingId, Long ticketPageId, BookingCancelState cancelState) {}
