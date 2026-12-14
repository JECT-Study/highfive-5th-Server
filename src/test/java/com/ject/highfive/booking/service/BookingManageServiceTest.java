package com.ject.highfive.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.ject.highfive.booking.dto.BookingConfirmRequest;
import com.ject.highfive.booking.dto.BookingConfirmResponse;
import com.ject.highfive.booking.dto.BookingListResponse;
import com.ject.highfive.booking.dto.SalesSummaryResponse;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.entity.BookingPayType;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.exception.BookingErrorCode;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.TestClock;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.AccountOwnerReader;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class BookingManageServiceTest {

  private static final Long CONCERT_ID = 1L;
  private static final Long HOST_BAND_ID = 10L;
  private static final Long USER_ID = 100L;
  private static final Long OWNER_ID = 200L;

  @Mock ConcertRepository concertRepository;
  @Mock TicketPageRepository ticketPageRepository;
  @Mock BookingRepository bookingRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Mock AccountOwnerReader accountOwnerReader;
  @Mock ConcertSnapshotMapper concertSnapshotMapper;
  @InjectMocks BookingManageService service;
  @Mock TicketRepository ticketRepository;
  @Spy Clock clock = TestClock.fixed();

  // 출연 팀은 소음공장(3번)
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
        List.of(new ConcertSnapshot.Team(3L, "소음공장", 1, List.of())));
  }

  private Booking booking(Long invitedBandId) {
    return Booking.builder()
        .ticketPageId(1L)
        .name("홍길동")
        .phone("01012345678")
        .passwordHash("hash")
        .depositorName("홍길동")
        .quantity(2)
        .price(15000)
        .invitedBandId(invitedBandId)
        .payType(BookingPayType.ONLINE)
        .appliedAt(LocalDateTime.of(2026, 1, 10, 12, 0))
        .build();
  }

  // 사용자는 소음공장(3번) 멤버, 계좌 주인은 다른 사람(OWNER_ID)
  private void givenPage() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert(HOST_BAND_ID)));
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID)).willReturn(Set.of(3L));
    TicketPage page = TicketPageFixture.ticketPage(CONCERT_ID);
    ReflectionTestUtils.setField(page, "id", 1L);
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(page));
    given(accountOwnerReader.resolveOwnerUserId(any(), any())).willReturn(OWNER_ID);
  }

  @Test
  @DisplayName("명단은 번호 뒷자리만, 초대 밴드는 이름으로, 건수는 없는 상태도 0으로 준다")
  void listsBookings() {
    givenPage();
    given(concertPermissionChecker.isLeader(USER_ID, 3L)).willReturn(false);
    given(concertSnapshotMapper.read(any())).willReturn(snapshot());
    given(bookingRepository.search(any(), any(), any()))
        .willReturn(List.of(booking(3L), booking(null)));
    given(bookingRepository.countByStatus(any())).willReturn(List.of());

    BookingListResponse response = service.list(CONCERT_ID, USER_ID, null, " ");

    assertThat(response.bookings().get(0).phoneLast4()).isEqualTo("5678");
    assertThat(response.bookings().get(0).invitedBandName()).isEqualTo("소음공장");
    assertThat(response.bookings().get(1).invitedBandName()).isNull();
    assertThat(response.counts()).containsEntry(BookingStatus.PAYMENT_PENDING, 0L);
    assertThat(response.canManagePayment()).isFalse();
    assertThat(response.canViewPhone()).isFalse();
  }

  @Test
  @DisplayName("참여 팀 대표자는 전체 번호를 볼 수 있다")
  void leaderCanViewPhone() {
    givenPage();
    given(concertPermissionChecker.isLeader(USER_ID, 3L)).willReturn(true);
    given(bookingRepository.findById(5L)).willReturn(Optional.of(booking(null)));

    assertThat(service.getPhone(CONCERT_ID, USER_ID, 5L).phone()).isEqualTo("01012345678");
  }

  @Test
  @DisplayName("대표자도 계좌 주인도 아니면 전체 번호를 볼 수 없다")
  void memberCannotViewPhone() {
    givenPage();
    given(concertPermissionChecker.isLeader(USER_ID, 3L)).willReturn(false);

    assertThatThrownBy(() -> service.getPhone(CONCERT_ID, USER_ID, 5L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
  }

  // 락으로 페이지를 찾고, 계좌 주인은 ownerId
  private void givenLockedPage(Long ownerId) {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert(HOST_BAND_ID)));
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID)).willReturn(Set.of(3L));
    TicketPage page = TicketPageFixture.ticketPage(CONCERT_ID);
    ReflectionTestUtils.setField(page, "id", 1L);
    given(ticketPageRepository.findForUpdateByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(page));
    given(accountOwnerReader.resolveOwnerUserId(any(), any())).willReturn(ownerId);
  }

  @Test
  @DisplayName("계좌 주인이 입금 확인하면 입금 완료가 되고 수량만큼 QR을 발급한다")
  void ownerConfirms() {
    givenLockedPage(USER_ID);
    Booking first = booking(null);
    Booking second = booking(3L);
    given(bookingRepository.findAllById(List.of(5L, 6L))).willReturn(List.of(first, second));

    BookingConfirmResponse response =
        service.confirm(CONCERT_ID, USER_ID, new BookingConfirmRequest(List.of(5L, 6L, 5L)));

    assertThat(response.confirmedCount()).isEqualTo(2);
    assertThat(first.getStatus()).isEqualTo(BookingStatus.PAID);
    assertThat(first.getPaidBy()).isEqualTo(USER_ID);
    // 2매씩 2건
    verify(ticketRepository, times(4)).save(any(Ticket.class));
  }

  @Test
  @DisplayName("계좌 주인이 아니면 입금 확인할 수 없다")
  void nonOwnerCannotConfirm() {
    givenLockedPage(OWNER_ID);

    assertThatThrownBy(
            () -> service.confirm(CONCERT_ID, USER_ID, new BookingConfirmRequest(List.of(5L))))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
  }

  @Test
  @DisplayName("입금 대기가 아닌 건이 섞이면 전부 거절한다")
  void rejectsWhenNotPending() {
    givenLockedPage(USER_ID);
    Booking pending = booking(null);
    Booking canceled = booking(null);
    canceled.cancel(LocalDateTime.of(2026, 1, 10, 13, 0));
    given(bookingRepository.findAllById(List.of(5L, 6L))).willReturn(List.of(pending, canceled));

    assertThatThrownBy(
            () -> service.confirm(CONCERT_ID, USER_ID, new BookingConfirmRequest(List.of(5L, 6L))))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.NOT_PAYMENT_PENDING);
    assertThat(pending.getStatus()).isEqualTo(BookingStatus.PAYMENT_PENDING);
    verify(ticketRepository, never()).save(any());
  }

  @Test
  @DisplayName("없는 신청이나 다른 공연의 신청이 섞이면 BOOKING_006")
  void rejectsUnknownBooking() {
    givenLockedPage(USER_ID);
    given(bookingRepository.findAllById(List.of(5L, 6L))).willReturn(List.of(booking(null)));

    assertThatThrownBy(
            () -> service.confirm(CONCERT_ID, USER_ID, new BookingConfirmRequest(List.of(5L, 6L))))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.BOOKING_NOT_FOUND);
  }

  private Booking paidBooking() {
    Booking booking = booking(null);
    booking.confirmPayment(USER_ID, LocalDateTime.of(2026, 1, 10, 13, 0));
    return booking;
  }

  private Ticket enteredTicket() {
    Ticket ticket = Ticket.issue(1L);
    ReflectionTestUtils.setField(ticket, "enteredAt", LocalDateTime.of(2026, 2, 1, 18, 30));
    return ticket;
  }

  @Test
  @DisplayName("확인 취소하면 입금 대기로 돌아가고 QR을 지운다")
  void revertsPayment() {
    givenLockedPage(USER_ID);
    Booking booking = paidBooking();
    given(bookingRepository.findById(5L)).willReturn(Optional.of(booking));
    List<Ticket> tickets = List.of(Ticket.issue(1L), Ticket.issue(1L));
    given(ticketRepository.findByBookingIdOrderByIdAsc(any())).willReturn(tickets);

    service.revertPayment(CONCERT_ID, USER_ID, 5L);

    assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAYMENT_PENDING);
    verify(ticketRepository).deleteAll(tickets);
  }

  @Test
  @DisplayName("입금 대기 건은 확인 취소할 수 없다")
  void cannotRevertPending() {
    givenLockedPage(USER_ID);
    given(bookingRepository.findById(5L)).willReturn(Optional.of(booking(null)));

    assertThatThrownBy(() -> service.revertPayment(CONCERT_ID, USER_ID, 5L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.NOT_PAID);
  }

  @Test
  @DisplayName("1매라도 입장했으면 확인 취소할 수 없다")
  void cannotRevertEntered() {
    givenLockedPage(USER_ID);
    Booking booking = paidBooking();
    given(bookingRepository.findById(5L)).willReturn(Optional.of(booking));
    given(ticketRepository.findByBookingIdOrderByIdAsc(any()))
        .willReturn(List.of(enteredTicket(), Ticket.issue(1L)));

    assertThatThrownBy(() -> service.revertPayment(CONCERT_ID, USER_ID, 5L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.ALREADY_ENTERED);
    assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAID);
  }

  @Test
  @DisplayName("환불 필요 건을 취소 완료로 바꾼다")
  void completesCancel() {
    givenLockedPage(USER_ID);
    Booking booking = paidBooking();
    booking.cancel(LocalDateTime.of(2026, 1, 10, 14, 0));
    given(bookingRepository.findById(5L)).willReturn(Optional.of(booking));

    service.completeCancel(CONCERT_ID, USER_ID, 5L);

    assertThat(booking.getCancelState()).isEqualTo(BookingCancelState.CANCEL_DONE);
    assertThat(booking.getCancelDoneBy()).isEqualTo(USER_ID);
  }

  @Test
  @DisplayName("취소 완료는 되돌리거나 다시 처리할 수 없다")
  void cannotCompleteTwice() {
    givenLockedPage(USER_ID);
    Booking booking = booking(null);
    booking.cancel(LocalDateTime.of(2026, 1, 10, 14, 0));
    booking.completeCancel(USER_ID, LocalDateTime.of(2026, 1, 10, 15, 0));
    given(bookingRepository.findById(5L)).willReturn(Optional.of(booking));

    assertThatThrownBy(() -> service.completeCancel(CONCERT_ID, USER_ID, 5L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.NOT_CANCEL_PENDING);
  }

  private record Sum(Long getBandId, long getQuantity, long getAmount)
      implements BookingRepository.BandSum {}

  @Test
  @DisplayName("팀별 집계: 전체는 밴드별과 선택 안함의 합이고, 신청이 없는 밴드도 0으로 나온다")
  void summarizesByBand() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert(HOST_BAND_ID)));
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID)).willReturn(Set.of(3L));
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(TicketPageFixture.ticketPage(CONCERT_ID)));
    given(concertSnapshotMapper.read(any())).willReturn(snapshot());
    // 입금 확인은 선택 안함 2매만, 소음공장(3번)은 입금 확인 뒤 1매 취소
    given(bookingRepository.sumByInvitedBand(any(), any()))
        .willReturn(List.of(new Sum(null, 2, 30000)));
    given(bookingRepository.sumPaidThenCanceledByInvitedBand(any(), any()))
        .willReturn(List.of(new Sum(3L, 1, 15000)));

    SalesSummaryResponse response = service.summary(CONCERT_ID, USER_ID);

    assertThat(response.bands()).hasSize(1);
    assertThat(response.bands().get(0).bandName()).isEqualTo("소음공장");
    assertThat(response.bands().get(0).amount())
        .isEqualTo(new SalesSummaryResponse.Amount(0, 1, 15000));
    assertThat(response.none()).isEqualTo(new SalesSummaryResponse.Amount(30000, 0, 0));
    assertThat(response.total()).isEqualTo(new SalesSummaryResponse.Amount(30000, 1, 15000));
  }
}
