package com.ject.highfive.booking.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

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

  @Test
  @DisplayName("입금 대기에서 취소하면 입금 확인 필요")
  void cancelPendingNeedsPaymentCheck() {
    Booking booking = booking(15000, BookingPayType.ONLINE);

    booking.cancel(NOW);

    assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELED);
    assertThat(booking.getCancelState()).isEqualTo(BookingCancelState.PAYMENT_CHECK_NEEDED);
    assertThat(booking.getCanceledAt()).isEqualTo(NOW);
    assertThat(booking.hasTickets()).isFalse();
  }

  @Test
  @DisplayName("입금 확인된 유료 신청을 취소하면 환불 필요")
  void cancelPaidNeedsRefund() {
    Booking booking = booking(15000, BookingPayType.ONLINE);
    // 입금 확인(#41) 전이라 상태를 직접 바꾼다
    ReflectionTestUtils.setField(booking, "status", BookingStatus.PAID);

    booking.cancel(NOW);

    assertThat(booking.getCancelState()).isEqualTo(BookingCancelState.REFUND_NEEDED);
  }

  @Test
  @DisplayName("무료·현장 신청을 취소하면 환불할 금액이 없어 바로 취소 완료")
  void cancelFreeOrOnsiteIsDone() {
    Booking free = booking(null, BookingPayType.ONLINE);
    Booking onsite = booking(15000, BookingPayType.ONSITE);

    free.cancel(NOW);
    onsite.cancel(NOW);

    assertThat(free.getCancelState()).isEqualTo(BookingCancelState.CANCEL_DONE);
    assertThat(onsite.getCancelState()).isEqualTo(BookingCancelState.CANCEL_DONE);
  }

  @Test
  @DisplayName("입금 확인하면 입금 완료가 되고 처리한 사람과 시각을 남긴다")
  void confirmsPayment() {
    Booking booking = booking(15000, BookingPayType.ONLINE);

    booking.confirmPayment(7L, NOW);

    assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAID);
    assertThat(booking.getPaidBy()).isEqualTo(7L);
    assertThat(booking.getPaidAt()).isEqualTo(NOW);
    assertThat(booking.hasTickets()).isTrue();
  }

  @Test
  @DisplayName("확인 취소하면 입금 대기로 돌아가고 입금 처리 기록을 비운다")
  void revertsPayment() {
    Booking booking = booking(15000, BookingPayType.ONLINE);
    booking.confirmPayment(7L, NOW);

    booking.revertPayment();

    assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAYMENT_PENDING);
    assertThat(booking.getPaidAt()).isNull();
    assertThat(booking.getPaidBy()).isNull();
  }

  @Test
  @DisplayName("취소 완료로 바꾸면 처리한 사람과 시각을 남기고 더는 처리할 건이 아니다")
  void completesCancel() {
    Booking booking = booking(15000, BookingPayType.ONLINE);
    booking.cancel(NOW);
    assertThat(booking.needsCancelProcessing()).isTrue();

    booking.completeCancel(7L, NOW);

    assertThat(booking.getCancelState()).isEqualTo(BookingCancelState.CANCEL_DONE);
    assertThat(booking.getCancelDoneBy()).isEqualTo(7L);
    assertThat(booking.getCancelDoneAt()).isEqualTo(NOW);
    assertThat(booking.needsCancelProcessing()).isFalse();
  }

  @Test
  @DisplayName("현장 신청이 입장하면 입장 완료가 되고 입금도 확인된 것으로 남긴다")
  void onsiteEnterConfirmsPayment() {
    Booking booking = booking(15000, BookingPayType.ONSITE);

    booking.enter(7L, NOW);

    assertThat(booking.getStatus()).isEqualTo(BookingStatus.ENTERED);
    assertThat(booking.getPaidAt()).isEqualTo(NOW);
    assertThat(booking.getPaidBy()).isEqualTo(7L);
  }

  @Test
  @DisplayName("입금 완료 신청이 입장하면 입금 처리 기록은 그대로 둔다")
  void paidEnterKeepsPayment() {
    Booking booking = booking(15000, BookingPayType.ONLINE);
    booking.confirmPayment(1L, NOW);

    booking.enter(7L, NOW.plusDays(1));

    assertThat(booking.getStatus()).isEqualTo(BookingStatus.ENTERED);
    assertThat(booking.getPaidBy()).isEqualTo(1L);
  }

  @Test
  @DisplayName("비밀번호를 4번 틀려도 잠기지 않고, 5번째에 30분 잠긴다")
  void locksOnFifthLookupFailure() {
    Booking booking = booking(15000, BookingPayType.ONLINE);

    for (int i = 0; i < 4; i++) {
      assertThat(booking.failLookup(NOW)).isFalse();
    }
    assertThat(booking.isLookupLocked(NOW)).isFalse();

    assertThat(booking.failLookup(NOW)).isTrue();
    assertThat(booking.isLookupLocked(NOW.plusMinutes(29))).isTrue();
    assertThat(booking.isLookupLocked(NOW.plusMinutes(30))).isFalse();
  }

  @Test
  @DisplayName("잠금이 끝난 뒤 한 번 틀리면 처음부터 다시 세어 바로 잠기지 않는다")
  void restartsCountAfterLockEnds() {
    Booking booking = booking(15000, BookingPayType.ONLINE);
    for (int i = 0; i < 5; i++) {
      booking.failLookup(NOW);
    }

    boolean locked = booking.failLookup(NOW.plusMinutes(30));

    assertThat(locked).isFalse();
    assertThat(booking.getLookupFailedCount()).isEqualTo(1);
    assertThat(booking.getLookupLockedUntil()).isNull();
  }

  @Test
  @DisplayName("실패 기록을 지우면 횟수와 잠금이 모두 풀린다")
  void clearLookupFailures() {
    Booking booking = booking(15000, BookingPayType.ONLINE);
    for (int i = 0; i < 5; i++) {
      booking.failLookup(NOW);
    }

    booking.clearLookupFailures();

    assertThat(booking.getLookupFailedCount()).isZero();
    assertThat(booking.isLookupLocked(NOW)).isFalse();
  }
}
