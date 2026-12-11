package com.ject.highfive.booking.event;

import com.ject.highfive.booking.entity.BookingCancelState;

// 관객이 신청을 취소했다 (#42). 커밋 후 주최 대표자·계좌 주인에게 알림을 보낸다
// (TicketNotificationListener)
public record BookingCanceledEvent(
    Long bookingId, Long ticketPageId, BookingCancelState cancelState) {}
