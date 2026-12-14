package com.ject.highfive.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.booking.dto.MyTicketCancelAction;
import com.ject.highfive.booking.dto.MyTicketRequest;
import com.ject.highfive.booking.dto.MyTicketResponse;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.event.BookingCanceledEvent;
import com.ject.highfive.booking.exception.BookingErrorCode;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.BookingFixture;
import com.ject.highfive.support.TestClock;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MyTicketServiceTest {

  private static final String SLUG = "abc";
  private static final String PHONE = "01012345678";
  private static final MyTicketRequest REQUEST = new MyTicketRequest("010-1234-5678", "1234");

  @Mock TicketPageRepository ticketPageRepository;
  @Mock BookingRepository bookingRepository;
  @Mock TicketRepository ticketRepository;
  @Mock ConcertSnapshotMapper concertSnapshotMapper;
  @Mock PasswordEncoder passwordEncoder;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks MyTicketService service;
  @Mock ApplicationEventPublisher eventPublisher;
  @Mock BookingLookupAttemptRecorder lookupAttemptRecorder;

  private ConcertSnapshot snapshot() {
    return new ConcertSnapshot(
        "겨울 합동공연",
        List.of(Genre.ROCK),
        null,
        LocalDate.of(2026, 2, 1),
        LocalTime.of(19, 0),
        LocalTime.of(21, 0),
        "SEOUL",
        "홍대 롤링홀",
        null,
        null,
        List.of());
  }

  // 입금 확인(#41) 전이라 상태를 직접 바꾼다
  private Booking paidBooking() {
    Booking booking = BookingFixture.booking(1L, PHONE);
    ReflectionTestUtils.setField(booking, "status", BookingStatus.PAID);
    ReflectionTestUtils.setField(booking, "paidAt", LocalDateTime.of(2026, 1, 10, 13, 0));
    return booking;
  }

  private Ticket enteredTicket() {
    Ticket ticket = Ticket.issue(1L);
    ReflectionTestUtils.setField(ticket, "enteredAt", LocalDateTime.of(2026, 2, 1, 18, 30));
    return ticket;
  }

  private void givenLatest(TicketPage page, Booking booking) {
    given(ticketPageRepository.findBySlugAndDeactivatedAtIsNull(SLUG))
        .willReturn(Optional.of(page));
    given(bookingRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(any(), eq(PHONE)))
        .willReturn(Optional.of(booking));
  }

  // 번호·비밀번호가 맞고 QR 목록까지 준비한다
  private void givenFound(TicketPage page, Booking booking, List<Ticket> tickets) {
    givenLatest(page, booking);
    given(passwordEncoder.matches("1234", BookingFixture.PASSWORD_HASH)).willReturn(true);
    given(concertSnapshotMapper.read(any())).willReturn(snapshot());
    given(ticketRepository.findByBookingIdOrderByIdAsc(any())).willReturn(tickets);
  }

  @Test
  @DisplayName("입금 대기는 입금 계좌를 주고 QR 없이 신청 취소 버튼을 준다")
  void pendingShowsAccount() {
    givenFound(TicketPageFixture.ticketPage(1L), BookingFixture.booking(1L, PHONE), List.of());

    MyTicketResponse response = service.get(SLUG, REQUEST);

    assertThat(response.status()).isEqualTo(BookingStatus.PAYMENT_PENDING);
    assertThat(response.account()).isNotNull();
    assertThat(response.tickets()).isEmpty();
    assertThat(response.cancelAction()).isEqualTo(MyTicketCancelAction.CANCEL);
    assertThat(response.cancelDeadlinePassed()).isFalse();
  }

  @Test
  @DisplayName("입금 완료는 1매당 QR과 취소/환불 버튼을 준다")
  void paidShowsQrs() {
    givenFound(
        TicketPageFixture.ticketPage(1L),
        paidBooking(),
        List.of(Ticket.issue(1L), Ticket.issue(1L)));

    MyTicketResponse response = service.get(SLUG, REQUEST);

    assertThat(response.account()).isNull();
    assertThat(response.tickets()).hasSize(2);
    assertThat(response.cancelAction()).isEqualTo(MyTicketCancelAction.REFUND);
  }

  @Test
  @DisplayName("1매라도 입장하면 입장 인원을 주고 취소 버튼을 숨긴다")
  void enteredHidesCancel() {
    givenFound(
        TicketPageFixture.ticketPage(1L),
        paidBooking(),
        List.of(enteredTicket(), Ticket.issue(1L)));

    MyTicketResponse response = service.get(SLUG, REQUEST);

    assertThat(response.enteredCount()).isEqualTo(1);
    assertThat(response.tickets().get(0).entered()).isTrue();
    assertThat(response.cancelAction()).isEqualTo(MyTicketCancelAction.NONE);
  }

  @Test
  @DisplayName("취소 마감이 지났으면 알려 준다")
  void tellsDeadlinePassed() {
    TicketPage page = TicketPageFixture.ticketPage(1L);
    // TestClock 오늘(2026-01-10)보다 앞
    ReflectionTestUtils.setField(page, "cancelDeadline", LocalDateTime.of(2026, 1, 1, 0, 0));
    givenFound(page, BookingFixture.booking(1L, PHONE), List.of());

    assertThat(service.get(SLUG, REQUEST).cancelDeadlinePassed()).isTrue();
  }

  @Test
  @DisplayName("그 번호의 신청이 없으면 BOOKING_006")
  void notFound() {
    given(ticketPageRepository.findBySlugAndDeactivatedAtIsNull(SLUG))
        .willReturn(Optional.of(TicketPageFixture.ticketPage(1L)));
    given(bookingRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(any(), eq(PHONE)))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> service.get(SLUG, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.BOOKING_NOT_FOUND);
  }

  @Test
  @DisplayName("비밀번호가 틀리면 BOOKING_007")
  void wrongPassword() {
    givenLatest(TicketPageFixture.ticketPage(1L), BookingFixture.booking(1L, PHONE));
    given(passwordEncoder.matches("1234", BookingFixture.PASSWORD_HASH)).willReturn(false);

    assertThatThrownBy(() -> service.get(SLUG, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.LOOKUP_FAILED);
  }

  private void givenLockedFound(TicketPage page, Booking booking, List<Ticket> tickets) {
    given(ticketPageRepository.findForUpdateBySlugAndDeactivatedAtIsNull(SLUG))
        .willReturn(Optional.of(page));
    given(bookingRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(any(), eq(PHONE)))
        .willReturn(Optional.of(booking));
    given(passwordEncoder.matches("1234", BookingFixture.PASSWORD_HASH)).willReturn(true);
    given(ticketRepository.findByBookingIdOrderByIdAsc(any())).willReturn(tickets);
  }

  @Test
  @DisplayName("입금 대기 신청을 취소하면 입금 확인 필요가 된다")
  void cancelsPending() {
    Booking booking = BookingFixture.booking(1L, PHONE);
    givenLockedFound(TicketPageFixture.ticketPage(1L), booking, List.of());
    given(concertSnapshotMapper.read(any())).willReturn(snapshot());

    MyTicketResponse response = service.cancel(SLUG, REQUEST);

    assertThat(response.status()).isEqualTo(BookingStatus.CANCELED);
    assertThat(booking.getCancelState()).isEqualTo(BookingCancelState.PAYMENT_CHECK_NEEDED);
    assertThat(response.refund()).isNull();

    verify(eventPublisher)
        .publishEvent(
            new BookingCanceledEvent(null, null, BookingCancelState.PAYMENT_CHECK_NEEDED));
  }

  @Test
  @DisplayName("입금 완료 신청을 취소하면 QR이 꺼지고 환불 처리 중이 된다")
  void cancelsPaid() {
    givenLockedFound(TicketPageFixture.ticketPage(1L), paidBooking(), List.of(Ticket.issue(1L)));
    given(concertSnapshotMapper.read(any())).willReturn(snapshot());

    MyTicketResponse response = service.cancel(SLUG, REQUEST);

    assertThat(response.tickets()).isEmpty();
    assertThat(response.refund()).isEqualTo(MyTicketResponse.Refund.IN_PROGRESS);
    assertThat(response.cancelAction()).isEqualTo(MyTicketCancelAction.NONE);

    verify(eventPublisher)
        .publishEvent(new BookingCanceledEvent(null, null, BookingCancelState.REFUND_NEEDED));
  }

  @Test
  @DisplayName("1매라도 입장했으면 BOOKING_008")
  void cannotCancelEntered() {
    Booking booking = paidBooking();
    givenLockedFound(TicketPageFixture.ticketPage(1L), booking, List.of(enteredTicket()));

    assertThatThrownBy(() -> service.cancel(SLUG, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.CANNOT_CANCEL);
    assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAID);

    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("이미 취소한 신청은 BOOKING_008")
  void cannotCancelTwice() {
    Booking booking = BookingFixture.booking(1L, PHONE);
    booking.cancel(LocalDateTime.of(2026, 1, 9, 12, 0));
    givenLockedFound(TicketPageFixture.ticketPage(1L), booking, List.of());

    assertThatThrownBy(() -> service.cancel(SLUG, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.CANNOT_CANCEL);
  }

  @Test
  @DisplayName("취소 마감이 지났으면 BOOKING_009")
  void cannotCancelAfterDeadline() {
    TicketPage page = TicketPageFixture.ticketPage(1L);
    ReflectionTestUtils.setField(page, "cancelDeadline", LocalDateTime.of(2026, 1, 1, 0, 0));
    Booking booking = BookingFixture.booking(1L, PHONE);
    givenLockedFound(page, booking, List.of());

    assertThatThrownBy(() -> service.cancel(SLUG, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.CANCEL_DEADLINE_PASSED);
    assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAYMENT_PENDING);
  }

  // TestClock 기준 지금 (2026-01-10 00:00)
  private static final LocalDateTime CLOCK_NOW = LocalDateTime.of(2026, 1, 10, 0, 0);

  @Test
  @DisplayName("비밀번호가 틀리면 실패를 기록하고, 아직 안 잠겼으면 BOOKING_007")
  void wrongPasswordRecordsFailure() {
    Booking booking = BookingFixture.booking(1L, PHONE);
    ReflectionTestUtils.setField(booking, "id", 10L);
    givenLatest(TicketPageFixture.ticketPage(1L), booking);
    given(passwordEncoder.matches("1234", BookingFixture.PASSWORD_HASH)).willReturn(false);
    given(lookupAttemptRecorder.recordFailure(10L, CLOCK_NOW)).willReturn(false);

    assertThatThrownBy(() -> service.get(SLUG, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.LOOKUP_FAILED);
    verify(lookupAttemptRecorder).recordFailure(10L, CLOCK_NOW);
  }

  @Test
  @DisplayName("이번 실패로 잠기면 BOOKING_022")
  void fifthFailureLocks() {
    Booking booking = BookingFixture.booking(1L, PHONE);
    ReflectionTestUtils.setField(booking, "id", 10L);
    givenLatest(TicketPageFixture.ticketPage(1L), booking);
    given(passwordEncoder.matches("1234", BookingFixture.PASSWORD_HASH)).willReturn(false);
    given(lookupAttemptRecorder.recordFailure(10L, CLOCK_NOW)).willReturn(true);

    assertThatThrownBy(() -> service.get(SLUG, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.LOOKUP_LOCKED);
  }

  @Test
  @DisplayName("잠긴 동안에는 비밀번호를 비교하지 않고 BOOKING_022")
  void lockedRejectsWithoutCheckingPassword() {
    Booking booking = BookingFixture.booking(1L, PHONE);
    for (int i = 0; i < 5; i++) {
      booking.failLookup(CLOCK_NOW);
    }
    givenLatest(TicketPageFixture.ticketPage(1L), booking);

    assertThatThrownBy(() -> service.get(SLUG, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.LOOKUP_LOCKED);
    verify(passwordEncoder, never()).matches(any(), any());
    verify(lookupAttemptRecorder, never()).recordFailure(any(), any());
  }

  @Test
  @DisplayName("틀린 적이 있는데 맞히면 실패 기록을 지운다")
  void successClearsFailures() {
    Booking booking = BookingFixture.booking(1L, PHONE);
    ReflectionTestUtils.setField(booking, "id", 10L);
    booking.failLookup(CLOCK_NOW);
    booking.failLookup(CLOCK_NOW);
    givenFound(TicketPageFixture.ticketPage(1L), booking, List.of());

    service.get(SLUG, REQUEST);

    verify(lookupAttemptRecorder).clearFailures(10L);
    assertThat(booking.getLookupFailedCount()).isZero();
  }

  @Test
  @DisplayName("틀린 적이 없으면 맞혀도 실패 기록을 건드리지 않는다")
  void successWithoutFailuresSkipsClear() {
    givenFound(TicketPageFixture.ticketPage(1L), BookingFixture.booking(1L, PHONE), List.of());

    service.get(SLUG, REQUEST);

    verify(lookupAttemptRecorder, never()).clearFailures(any());
  }
}
