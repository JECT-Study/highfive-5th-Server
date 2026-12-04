package com.ject.highfive.booking.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BookingTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 10, 12, 0);

  private Booking booking(Integer price, BookingPayType payType) {
    return Booking.builder()
        .ticketPageId(1L)
        .name("홍길동")
        .phone("01012345678")
        .passwordHash("hash")
        .depositorName("홍길동")
        .quantity(2)
        .price(price)
        .payType(payType)
        .appliedAt(NOW)
        .build();
  }

  @Test
  @DisplayName("유료 온라인 신청은 입금 대기이고 금액은 가격 x 수량이다")
  void onlinePaidBookingWaitsForPayment() {
    Booking booking = booking(15000, BookingPayType.ONLINE);

    assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAYMENT_PENDING);
    assertThat(booking.getAmount()).isEqualTo(30000);
    assertThat(booking.hasTickets()).isFalse();
  }

  @Test
  @DisplayName("현장 결제 신청은 현장 상태이고 QR을 가진다")
  void onsiteBookingHasTickets() {
    Booking booking = booking(15000, BookingPayType.ONSITE);

    assertThat(booking.getStatus()).isEqualTo(BookingStatus.ONSITE);
    assertThat(booking.hasTickets()).isTrue();
  }

  @Test
  @DisplayName("무료 공연은 신청과 동시에 입금 완료이고 금액은 0이다")
  void freeBookingIsPaidImmediately() {
    Booking booking = booking(null, BookingPayType.ONSITE);

    assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAID);
    assertThat(booking.getPaidAt()).isEqualTo(NOW);
    assertThat(booking.getAmount()).isZero();
    assertThat(booking.getPayType()).isEqualTo(BookingPayType.ONLINE);
  }
}
