package com.ject.highfive.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingRecord;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.repository.BookingPhoneVerificationRepository;
import com.ject.highfive.booking.repository.BookingRecordRepository;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.support.BookingFixture;
import com.ject.highfive.support.TestClock;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class BookingPrivacyPurgeServiceTest {

  private static final Long PAGE_ID = 1L;

  @Mock TicketPageRepository ticketPageRepository;
  @Mock BookingRepository bookingRepository;
  @Mock TicketRepository ticketRepository;
  @Mock BookingPhoneVerificationRepository verificationRepository;
  @Mock BookingRecordRepository bookingRecordRepository;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks BookingPrivacyPurgeService service;

  private record Target(Long getTicketPageId, Long getConcertId, LocalDate getPerformDate)
      implements TicketPageRepository.PurgeTarget {}

  private static final Target TARGET = new Target(PAGE_ID, 7L, LocalDate.of(2025, 6, 1));

  private Booking booking(Long id, String phone) {
    Booking booking = BookingFixture.booking(PAGE_ID, phone);
    ReflectionTestUtils.setField(booking, "id", id);
    return booking;
  }

  private TicketPage givenPage() {
    TicketPage page = TicketPageFixture.ticketPage(7L);
    ReflectionTestUtils.setField(page, "id", PAGE_ID);
    given(ticketPageRepository.findById(PAGE_ID)).willReturn(Optional.of(page));
    return page;
  }

  @Test
  @DisplayName("거래 기록을 보관한 뒤 인증 기록·QR·신청을 지우고 페이지의 계좌·문의처를 지운다")
  void archivesThenDeletes() {
    final TicketPage page = givenPage();
    Booking paid = booking(10L, "01011112222");
    Booking canceled = booking(11L, "01033334444");
    canceled.cancel(LocalDateTime.of(2025, 5, 20, 12, 0));
    given(bookingRepository.findByTicketPageId(PAGE_ID)).willReturn(List.of(paid, canceled));
    List<Ticket> tickets = List.of(Ticket.issue(10L), Ticket.issue(10L));
    given(ticketRepository.findByBookingIdIn(List.of(10L, 11L))).willReturn(tickets);

    int purged = service.purge(TARGET);

    assertThat(purged).isEqualTo(2);
    ArgumentCaptor<List<BookingRecord>> records = ArgumentCaptor.forClass(List.class);
    verify(bookingRecordRepository).saveAll(records.capture());
    // 계약·결제 기록 2행 + 취소 건의 분쟁 기록 1행
    assertThat(records.getValue()).hasSize(3);
    verify(verificationRepository).deleteByTicketPageId(PAGE_ID);
    verify(ticketRepository).deleteAll(tickets);
    verify(bookingRepository).deleteAll(List.of(paid, canceled));
    assertThat(page.isPersonalInfoPurged()).isTrue();
  }

  @Test
  @DisplayName("신청이 없는 페이지도 계좌·문의처는 지운다")
  void purgesPageWithoutBookings() {
    TicketPage page = givenPage();
    given(bookingRepository.findByTicketPageId(PAGE_ID)).willReturn(List.of());

    assertThat(service.purge(TARGET)).isZero();

    verify(ticketRepository, never()).findByBookingIdIn(any());
    assertThat(page.isPersonalInfoPurged()).isTrue();
  }

  @Test
  @DisplayName("이미 파기한 페이지는 건너뛴다")
  void skipsPurgedPage() {
    TicketPage page = givenPage();
    page.purgePersonalInfo(LocalDateTime.of(2026, 1, 1, 3, 30));

    assertThat(service.purge(TARGET)).isZero();

    verify(bookingRepository, never()).findByTicketPageId(any());
  }

  @Test
  @DisplayName("파기 기준일은 오늘로부터 6개월 전이다")
  void cutoffIsSixMonthsAgo() {
    service.findTargets();

    // TestClock 오늘 2026-01-10
    verify(ticketPageRepository).findPurgeTargets(LocalDate.of(2025, 7, 10));
  }
}
