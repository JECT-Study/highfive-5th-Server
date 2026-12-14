package com.ject.highfive.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.ject.highfive.booking.dto.BookingCreateRequest;
import com.ject.highfive.booking.dto.BookingCreateResponse;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingPayType;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.exception.BookingErrorCode;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.support.TestClock;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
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
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

  private static final String SLUG = "abc";
  private static final String PHONE = "01012345678";

  @Mock TicketPageRepository ticketPageRepository;
  @Mock BookingRepository bookingRepository;
  @Mock TicketRepository ticketRepository;
  @Mock ConcertSnapshotMapper concertSnapshotMapper;
  @Mock PasswordEncoder passwordEncoder;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks BookingService service;

  // TestClock 오늘(2026-01-10)보다 뒤의 공연, 출연 팀은 소음공장(3번)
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

  private BookingCreateRequest request(BookingPayType payType, int quantity, Long invitedBandId) {
    return new BookingCreateRequest(
        quantity, "홍길동", "010-1234-5678", payType, "홍길동", invitedBandId, "1234", "1234", true);
  }

  // 판매 중 페이지까지 준비한다
  private TicketPage givenSellingPage(TicketPage page) {
    given(passwordEncoder.encode("1234")).willReturn("hash");
    given(ticketPageRepository.findForUpdateBySlugAndDeactivatedAtIsNull(SLUG))
        .willReturn(Optional.of(page));
    given(concertSnapshotMapper.read(any())).willReturn(snapshot());
    return page;
  }

  // 같은 번호 없음, 이미 판매된 수량까지 준비한다
  private void givenAvailable(long soldCount) {
    given(bookingRepository.existsByTicketPageIdAndPhoneAndStatusNot(any(), any(), any()))
        .willReturn(false);
    given(bookingRepository.sumQuantityExcept(any(), any())).willReturn(soldCount);
    given(bookingRepository.save(any(Booking.class))).willAnswer(inv -> inv.getArgument(0));
  }

  @Test
  @DisplayName("온라인 유료 신청은 입금 대기이고 입금 계좌를 주며 QR은 아직 없다")
  void onlineBookingWaitsForPayment() {
    givenSellingPage(TicketPageFixture.ticketPage(1L));
    givenAvailable(0);

    BookingCreateResponse response = service.apply(SLUG, request(BookingPayType.ONLINE, 2, 3L));

    assertThat(response.status()).isEqualTo(BookingStatus.PAYMENT_PENDING);
    assertThat(response.amount()).isEqualTo(30000);
    assertThat(response.account()).isNotNull();
    assertThat(response.summary().invitedBandName()).isEqualTo("소음공장");
    verify(ticketRepository, never()).save(any());
  }

  @Test
  @DisplayName("저장하는 번호는 숫자만, 비밀번호는 해시만 저장한다")
  void storesNormalizedPhoneAndHash() {
    givenSellingPage(TicketPageFixture.ticketPage(1L));
    givenAvailable(0);

    service.apply(SLUG, request(BookingPayType.ONLINE, 1, null));

    ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
    verify(bookingRepository).save(saved.capture());
    assertThat(saved.getValue().getPhone()).isEqualTo(PHONE);
    assertThat(saved.getValue().getPasswordHash()).isEqualTo("hash");
  }

  @Test
  @DisplayName("현장 결제는 현장 상태이고 계좌 없이 수량만큼 QR을 바로 발급한다")
  void onsiteBookingIssuesTickets() {
    givenSellingPage(TicketPageFixture.ticketPage(1L));
    givenAvailable(0);

    BookingCreateResponse response = service.apply(SLUG, request(BookingPayType.ONSITE, 2, null));

    assertThat(response.status()).isEqualTo(BookingStatus.ONSITE);
    assertThat(response.account()).isNull();
    verify(ticketRepository, times(2)).save(any(Ticket.class));
  }

  @Test
  @DisplayName("무료 공연은 바로 입금 완료이고 QR을 발급한다")
  void freeBookingIsPaidImmediately() {
    givenSellingPage(TicketPageFixture.freeTicketPage(1L));
    givenAvailable(0);

    BookingCreateResponse response = service.apply(SLUG, request(BookingPayType.ONLINE, 1, null));

    assertThat(response.status()).isEqualTo(BookingStatus.PAID);
    assertThat(response.free()).isTrue();
    assertThat(response.account()).isNull();
    verify(ticketRepository, times(1)).save(any(Ticket.class));
  }

  @Test
  @DisplayName("비밀번호 확인이 다르면 거절한다")
  void rejectsPasswordMismatch() {
    BookingCreateRequest request =
        new BookingCreateRequest(
            1, "홍길동", PHONE, BookingPayType.ONLINE, "홍길동", null, "1234", "5678", true);

    assertThatThrownBy(() -> service.apply(SLUG, request))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.PASSWORD_MISMATCH);
  }

  @Test
  @DisplayName("일시중지한 페이지는 신청을 받지 않는다")
  void rejectsPausedPage() {
    TicketPage page = givenSellingPage(TicketPageFixture.ticketPage(1L));
    page.pause();

    assertThatThrownBy(() -> service.apply(SLUG, request(BookingPayType.ONLINE, 1, null)))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.NOT_ACCEPTING);
  }

  @Test
  @DisplayName("출연 밴드가 아닌 초대 밴드는 거절한다")
  void rejectsUnknownInvitedBand() {
    givenSellingPage(TicketPageFixture.ticketPage(1L));

    assertThatThrownBy(() -> service.apply(SLUG, request(BookingPayType.ONLINE, 1, 999L)))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.INVALID_INVITED_BAND);
  }

  @Test
  @DisplayName("같은 번호로 진행 중인 신청이 있으면 거절한다")
  void rejectsDuplicatePhone() {
    givenSellingPage(TicketPageFixture.ticketPage(1L));
    given(bookingRepository.existsByTicketPageIdAndPhoneAndStatusNot(any(), any(), any()))
        .willReturn(true);

    assertThatThrownBy(() -> service.apply(SLUG, request(BookingPayType.ONLINE, 1, null)))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.ALREADY_BOOKED);
  }

  @Test
  @DisplayName("남은 수량보다 많이 신청하면 거절한다")
  void rejectsOverSalesLimit() {
    givenSellingPage(TicketPageFixture.ticketPage(1L));
    given(bookingRepository.existsByTicketPageIdAndPhoneAndStatusNot(any(), any(), any()))
        .willReturn(false);
    // TicketPageFixture 판매 한도 100, 이미 99장 판매
    given(bookingRepository.sumQuantityExcept(any(), any())).willReturn(99L);

    assertThatThrownBy(() -> service.apply(SLUG, request(BookingPayType.ONLINE, 2, null)))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.QUANTITY_EXCEEDED);
    verify(bookingRepository, never()).save(any());
  }
}
