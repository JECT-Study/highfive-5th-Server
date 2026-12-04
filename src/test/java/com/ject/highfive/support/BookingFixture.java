package com.ject.highfive.support;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingPayType;
import java.time.LocalDateTime;

// 유료 온라인 신청 2매 (1장 15,000원). 비밀번호 해시는 형식만 맞춘 값
public final class BookingFixture {

  public static final String PASSWORD_HASH =
      "$2a$10$abcdefghijklmnopqrstuuJ0k5Qm4yJz8Yw2hT3uJ6m7k1XcV2b3C";

  private BookingFixture() {}

  public static Booking booking(Long ticketPageId, String phone) {
    return Booking.builder()
        .ticketPageId(ticketPageId)
        .name("홍길동")
        .phone(phone)
        .passwordHash(PASSWORD_HASH)
        .depositorName("홍길동")
        .quantity(2)
        .price(15000)
        .payType(BookingPayType.ONLINE)
        .appliedAt(LocalDateTime.of(2026, 1, 10, 12, 0))
        .build();
  }
}
