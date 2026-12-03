package com.ject.highfive.ticket.entity;

// 판매 중 → 일시중지 ↔ 판매 중, 판매 중·일시중지 → 판매 마감 (#34)
// 공연 일시가 지나 자동으로 마감되는 것은 DB에 쓰지 않고 응답을 만들 때 계산한다
public enum TicketPageStatus {
  SELLING,
  PAUSED,
  CLOSED
}
