package com.ject.highfive.booking.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class BookingRecordTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 10, 12, 0);
  private static final LocalDate PERFORM_DATE = LocalDate.of(2026, 2, 1);
  private static final Long CONCERT_ID = 7L;

  private Booking booking() {
    return Booking.builder()
        .ticketPageId(1L)
        .name("홍길동")
        .phone("01012345678")
        .passwordHash("hash")
        .depositorName("홍길동")
        .quantity(2)
        .price(15000)
        .invitedBandId(3L)
        .payType(BookingPayType.ONLINE)
        .appliedAt(NOW)
        .build();
  }

  private Ticket entered(LocalDateTime at) {
    Ticket ticket = Ticket.issue(1L);
    ticket.enter(9L, at);
    return ticket;
  }

  @Test
  @DisplayName("입장까지 끝난 신청은 계좌·결제 기록 1행만 남기고 5년 보관한다")
  void paidAndEnteredBooking() {
    Booking booking = booking();

    ReflectionTestUtils.setField(booking, "id", 5L);
    booking.confirmPayment(9L, NOW.plusHours(1));

    LocalDateTime lastEntered = LocalDateTime.of(2026, 2, 1, 18, 40);

    List<Ticket> tickets =
        List.of(entered(LocalDateTime.of(2026, 2, 1, 18, 30)), entered(lastEntered));

    List<BookingRecord> records = BookingRecord.archive(booking, CONCERT_ID, tickets, PERFORM_DATE);

    assertThat(records).hasSize(1);
    BookingRecord record = records.get(0);
    assertThat(record.getRecordType()).isEqualTo(BookingRecordType.CONTRACT_PAYMENT);
    assertThat(record.getAmount()).isEqualTo(30000);
    assertThat(record.getAppliedAt()).isEqualTo(NOW);
    assertThat(record.getPaidBy()).isEqualTo(9L);
    assertThat(record.getIssuedTicketCount()).isEqualTo(2);
    assertThat(record.getEnteredCount()).isEqualTo(2);
    assertThat(record.getLastEnteredAt()).isEqualTo(lastEntered);
    assertThat(record.getRetainUntil()).isEqualTo(LocalDate.of(2031, 2, 1));
    assertThat(record.getBookingId()).isEqualTo(5L);
  }

  @Test
  @DisplayName("환불 처리한 취소 건은 분쟁 기록 1행을 더 만들고 3년 보관한다")
  void canceledBookingAddsDispute() {
    Booking booking = booking();
    booking.confirmPayment(9L, NOW.plusHours(1));
    booking.cancel(NOW.plusDays(1));
    booking.completeCancel(9L, NOW.plusDays(2));

    List<BookingRecord> records =
        BookingRecord.archive(booking, CONCERT_ID, List.of(), PERFORM_DATE);

    assertThat(records)
        .extracting(BookingRecord::getRecordType)
        .containsExactly(BookingRecordType.CONTRACT_PAYMENT, BookingRecordType.DISPUTE);
    BookingRecord dispute = records.get(1);
    assertThat(dispute.getCancelState()).isEqualTo(BookingCancelState.CANCEL_DONE);
    assertThat(dispute.getCancelDoneBy()).isEqualTo(9L);
    assertThat(dispute.getRetainUntil()).isEqualTo(LocalDate.of(2029, 2, 1));
  }

  @Test
  @DisplayName("보관 기록에는 관객을 알아볼 수 있는 필드가 없다")
  void hasNoPersonalFields() {
    List<String> fieldNames =
        Arrays.stream(BookingRecord.class.getDeclaredFields()).map(Field::getName).toList();

    assertThat(fieldNames).doesNotContain("name", "phone", "depositorName", "passwordHash");
  }
}
