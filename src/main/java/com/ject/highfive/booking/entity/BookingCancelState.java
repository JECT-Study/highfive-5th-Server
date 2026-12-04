package com.ject.highfive.booking.entity;

// 취소된 신청의 처리 상태 (#42). 관객 화면에서는 환불 처리 중·환불 완료로 보여 준다
public enum BookingCancelState {
  REFUND_NEEDED,
  PAYMENT_CHECK_NEEDED,
  CANCEL_DONE
}
