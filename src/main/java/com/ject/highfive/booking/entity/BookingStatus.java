package com.ject.highfive.booking.entity;

// 입금 대기 → 입금 완료 → 입장, 현장 → 입장, 그리고 취소 (#37, #41, #42, #48)
public enum BookingStatus {
  PAYMENT_PENDING,
  PAID,
  ONSITE,
  ENTERED,
  CANCELED
}
