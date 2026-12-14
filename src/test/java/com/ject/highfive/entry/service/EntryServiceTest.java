package com.ject.highfive.entry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingPayType;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.entry.dto.EntryResponse;
import com.ject.highfive.entry.dto.EntryScanRequest;
import com.ject.highfive.entry.dto.EntrySearchResponse;
import com.ject.highfive.entry.dto.EntryStatusResponse;
import com.ject.highfive.entry.exception.EntryErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.ConcertFixture;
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
class EntryServiceTest {

  private static final Long CONCERT_ID = 1L;
  private static final Long USER_ID = 100L;
  private static final String TOKEN = "token";
  private static final EntryScanRequest REQUEST = new EntryScanRequest(TOKEN);

  @Mock ConcertRepository concertRepository;
  @Mock TicketPageRepository ticketPageRepository;
  @Mock BookingRepository bookingRepository;
  @Mock TicketRepository ticketRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Mock ConcertSnapshotMapper concertSnapshotMapper;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks EntryService service;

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

  // 페이지 1번의 2매 신청
  private Booking booking(BookingPayType payType, Long invitedBandId) {
    return Booking.builder()
        .ticketPageId(1L)
        .name("홍길동")
        .phone("01012345678")
        .passwordHash("hash")
        .depositorName("홍길동")
        .quantity(2)
        .price(15000)
        .invitedBandId(invitedBandId)
        .payType(payType)
        .appliedAt(LocalDateTime.of(2026, 1, 10, 12, 0))
        .build();
  }

  // 페이지 1번을 락으로 찾고, QR과 신청을 찾는다
  private void givenScan(Ticket ticket, Booking booking) {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert(10L)));
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID)).willReturn(Set.of(3L));
    TicketPage page = TicketPageFixture.ticketPage(CONCERT_ID);
    ReflectionTestUtils.setField(page, "id", 1L);
    given(ticketPageRepository.findForUpdateByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(page));
    given(ticketRepository.findByQrToken(TOKEN)).willReturn(Optional.of(ticket));
    given(bookingRepository.findById(any())).willReturn(Optional.of(booking));
  }

  @Test
  @DisplayName("현장 신청 QR을 스캔하면 1명 입장하고 입장 완료가 되며 남은 인원을 준다")
  void scansOnsiteTicket() {
    Ticket scanned = Ticket.issue(5L);
    Ticket other = Ticket.issue(5L);
    Booking booking = booking(BookingPayType.ONSITE, 3L);
    givenScan(scanned, booking);
    given(ticketRepository.findByBookingIdOrderByIdAsc(any())).willReturn(List.of(scanned, other));
    given(concertSnapshotMapper.read(any())).willReturn(snapshot());

    EntryResponse response = service.scan(CONCERT_ID, USER_ID, REQUEST);

    assertThat(scanned.isEntered()).isTrue();
    assertThat(scanned.getEnteredBy()).isEqualTo(USER_ID);
    assertThat(booking.getStatus()).isEqualTo(BookingStatus.ENTERED);
    assertThat(response.remainingCount()).isEqualTo(1);
    assertThat(response.phoneLast4()).isEqualTo("5678");
    assertThat(response.invitedBandName()).isEqualTo("소음공장");
  }

  @Test
  @DisplayName("이미 입장한 QR은 ENTRY_004")
  void rejectsReusedQr() {
    Ticket ticket = Ticket.issue(5L);
    ticket.enter(USER_ID, LocalDateTime.of(2026, 2, 1, 18, 30));
    givenScan(ticket, booking(BookingPayType.ONSITE, null));

    assertThatThrownBy(() -> service.scan(CONCERT_ID, USER_ID, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EntryErrorCode.ALREADY_ENTERED);
  }

  @Test
  @DisplayName("취소된 신청의 QR은 ENTRY_003")
  void rejectsCanceledBooking() {
    Ticket ticket = Ticket.issue(5L);
    Booking booking = booking(BookingPayType.ONSITE, null);
    booking.cancel(LocalDateTime.of(2026, 1, 10, 13, 0));
    givenScan(ticket, booking);

    assertThatThrownBy(() -> service.scan(CONCERT_ID, USER_ID, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EntryErrorCode.NOT_ENTERABLE);
    assertThat(ticket.isEntered()).isFalse();
  }

  @Test
  @DisplayName("다른 페이지(다른 공연)의 QR은 ENTRY_002")
  void rejectsOtherConcertQr() {
    Booking other = booking(BookingPayType.ONSITE, null);
    ReflectionTestUtils.setField(other, "ticketPageId", 2L);
    givenScan(Ticket.issue(5L), other);

    assertThatThrownBy(() -> service.scan(CONCERT_ID, USER_ID, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EntryErrorCode.OTHER_CONCERT_QR);
  }

  @Test
  @DisplayName("모르는 QR은 ENTRY_001")
  void rejectsUnknownQr() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert(10L)));
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID)).willReturn(Set.of(3L));
    given(ticketPageRepository.findForUpdateByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(TicketPageFixture.ticketPage(CONCERT_ID)));
    given(ticketRepository.findByQrToken(TOKEN)).willReturn(Optional.empty());

    assertThatThrownBy(() -> service.scan(CONCERT_ID, USER_ID, REQUEST))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EntryErrorCode.INVALID_QR);
  }

  private void givenMember() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert(10L)));
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID)).willReturn(Set.of(3L));
  }

  // 락으로 페이지 1번을 찾고, 신청을 찾는다
  private void givenEnterByBooking(Booking booking) {
    givenMember();
    TicketPage page = TicketPageFixture.ticketPage(CONCERT_ID);
    ReflectionTestUtils.setField(page, "id", 1L);
    given(ticketPageRepository.findForUpdateByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(page));
    given(bookingRepository.findById(5L)).willReturn(Optional.of(booking));
  }

  @Test
  @DisplayName("입금자명으로 찾으면 번호 뒷자리, 상태, 남은 입장 인원을 준다")
  void searchesByDepositor() {
    givenMember();
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(TicketPageFixture.ticketPage(CONCERT_ID)));
    Booking booking = booking(BookingPayType.ONSITE, 3L);
    ReflectionTestUtils.setField(booking, "id", 5L);
    given(bookingRepository.search(any(), any(), any())).willReturn(List.of(booking));
    Ticket entered = Ticket.issue(5L);
    entered.enter(USER_ID, LocalDateTime.of(2026, 2, 1, 18, 30));
    given(ticketRepository.findByBookingIdIn(List.of(5L)))
        .willReturn(List.of(entered, Ticket.issue(5L)));
    given(concertSnapshotMapper.read(any())).willReturn(snapshot());

    EntrySearchResponse response = service.search(CONCERT_ID, USER_ID, "길동");

    assertThat(response.bookings()).hasSize(1);
    assertThat(response.bookings().get(0).phoneLast4()).isEqualTo("5678");
    assertThat(response.bookings().get(0).status()).isEqualTo(BookingStatus.ONSITE);
    assertThat(response.bookings().get(0).remainingCount()).isEqualTo(1);
    assertThat(response.bookings().get(0).invitedBandName()).isEqualTo("소음공장");
  }

  @Test
  @DisplayName("검색어가 비면 빈 목록")
  void blankSearchReturnsEmpty() {
    givenMember();
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(TicketPageFixture.ticketPage(CONCERT_ID)));

    assertThat(service.search(CONCERT_ID, USER_ID, " ").bookings()).isEmpty();
  }

  @Test
  @DisplayName("고른 신청에서 아직 입장하지 않은 1명을 입장시킨다")
  void entersByBooking() {
    Booking booking = booking(BookingPayType.ONSITE, null);
    givenEnterByBooking(booking);
    Ticket first = Ticket.issue(5L);
    first.enter(USER_ID, LocalDateTime.of(2026, 2, 1, 18, 30));
    Ticket second = Ticket.issue(5L);
    given(ticketRepository.findByBookingIdOrderByIdAsc(any())).willReturn(List.of(first, second));
    given(concertSnapshotMapper.read(any())).willReturn(snapshot());

    EntryResponse response = service.enterByBooking(CONCERT_ID, USER_ID, 5L);

    assertThat(second.isEntered()).isTrue();
    assertThat(booking.getStatus()).isEqualTo(BookingStatus.ENTERED);
    assertThat(response.remainingCount()).isZero();
  }

  @Test
  @DisplayName("모두 입장한 신청은 ENTRY_005")
  void rejectsAllEntered() {
    givenEnterByBooking(booking(BookingPayType.ONSITE, null));
    Ticket ticket = Ticket.issue(5L);
    ticket.enter(USER_ID, LocalDateTime.of(2026, 2, 1, 18, 30));
    given(ticketRepository.findByBookingIdOrderByIdAsc(any())).willReturn(List.of(ticket));

    assertThatThrownBy(() -> service.enterByBooking(CONCERT_ID, USER_ID, 5L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EntryErrorCode.ALL_ENTERED);
  }

  @Test
  @DisplayName("입금 대기 신청은 ENTRY_003")
  void rejectsPendingByBooking() {
    givenEnterByBooking(booking(BookingPayType.ONLINE, null));

    assertThatThrownBy(() -> service.enterByBooking(CONCERT_ID, USER_ID, 5L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(EntryErrorCode.NOT_ENTERABLE);
  }

  @Test
  @DisplayName("입장 현황은 입금 확인 인원과 입장 인원을 주고, 판매 한도를 넘으면 경고한다")
  void showsStatus() {
    givenMember();
    // TicketPageFixture 판매 한도 100
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(TicketPageFixture.ticketPage(CONCERT_ID)));
    given(bookingRepository.sumQuantityByStatusIn(any(), any())).willReturn(80L);
    given(ticketRepository.countEnteredByTicketPageId(any())).willReturn(101L);

    EntryStatusResponse response = service.status(CONCERT_ID, USER_ID);

    assertThat(response.confirmedCount()).isEqualTo(80);
    assertThat(response.enteredCount()).isEqualTo(101);
    assertThat(response.overLimit()).isTrue();
  }
}
