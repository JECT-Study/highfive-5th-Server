package com.ject.highfive.booking.entity;

// 입금 시점 (#35). 무료 공연은 의미가 없어 ONLINE으로 저장한다
public enum BookingPayType {
  ONLINE,
  ONSITE
}
