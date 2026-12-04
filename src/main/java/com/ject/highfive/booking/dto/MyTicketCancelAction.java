package com.ject.highfive.booking.dto;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.entity.Ticket;
import java.util.List;

// 내 티켓의 취소 버튼 (#38, #42)
public enum MyTicketCancelAction {
  // 입금 확인된 유료: "취소/환불하기"
  REFUND,
  // 입금 대기·현장·무료: "신청 취소"
  CANCEL,
  // 취소됐거나 1매라도 입장한 티켓: 버튼 숨김
  NONE;

  public static MyTicketCancelAction of(Booking booking, List<Ticket> tickets) {
    boolean entered =
        booking.getStatus() == BookingStatus.ENTERED
            || tickets.stream().anyMatch(Ticket::isEntered);
    if (!booking.isActive() || entered) {
      return NONE;
    }
    return booking.isRefundable() ? REFUND : CANCEL;
  }
}
