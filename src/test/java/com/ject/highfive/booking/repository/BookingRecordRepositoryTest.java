package com.ject.highfive.booking.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingRecord;
import com.ject.highfive.booking.entity.BookingRecordType;
import com.ject.highfive.support.BookingFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

@MySqlRepositoryTest
class BookingRecordRepositoryTest {

  @Autowired BookingRecordRepository bookingRecordRepository;

  @Test
  @DisplayName("보관 기록을 저장하고 읽는다")
  void savesRecords() {
    Booking booking = BookingFixture.booking(1L, "01012345678");
    // 실제 파기에서는 DB에서 읽은 신청이라 id가 있다
    ReflectionTestUtils.setField(booking, "id", 5L);
    booking.cancel(LocalDateTime.of(2026, 1, 11, 12, 0));

    bookingRecordRepository.saveAllAndFlush(
        BookingRecord.archive(booking, 7L, List.of(), LocalDate.of(2026, 2, 1)));

    assertThat(bookingRecordRepository.findAll())
        .hasSize(2)
        .allSatisfy(record -> assertThat(record.getBookingId()).isEqualTo(5L));
  }

  @Test
  @DisplayName("보관 기한이 오늘보다 앞선 기록만 지운다")
  void deletesExpiredRecords() {
    Booking booking = BookingFixture.booking(1L, "01012345678");
    ReflectionTestUtils.setField(booking, "id", 5L);
    booking.cancel(LocalDateTime.of(2026, 1, 11, 12, 0));
    // 공연 2026-02-01 → 분쟁 기록 2029-02-01, 계약·결제 기록 2031-02-01까지
    bookingRecordRepository.saveAllAndFlush(
        BookingRecord.archive(booking, 7L, List.of(), LocalDate.of(2026, 2, 1)));

    int deleted = bookingRecordRepository.deleteExpired(LocalDate.of(2029, 2, 2));

    assertThat(deleted).isEqualTo(1);
    assertThat(bookingRecordRepository.findAll())
        .extracting(BookingRecord::getRecordType)
        .containsExactly(BookingRecordType.CONTRACT_PAYMENT);
  }
}
