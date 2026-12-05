package com.ject.highfive.booking.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.tuple;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingPayType;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.BookingFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MySqlRepositoryTest
class BookingRepositoryTest {

  @Autowired BookingRepository bookingRepository;
  @Autowired TicketRepository ticketRepository;
  @Autowired TicketPageRepository ticketPageRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;

  private Long ticketPageId;

  @BeforeEach
  void savePage() {
    Long host = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Long concertId = concertRepository.saveAndFlush(ConcertFixture.concert(host)).getId();
    ticketPageId =
        ticketPageRepository.saveAndFlush(TicketPageFixture.ticketPage(concertId)).getId();
  }

  @Test
  @DisplayName("같은 페이지에 같은 번호로 진행 중인 신청이 있는지 확인한다")
  void findsActiveBookingByPhone() {
    bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01012345678"));

    assertThat(
            bookingRepository.existsByTicketPageIdAndPhoneAndStatusNot(
                ticketPageId, "01012345678", BookingStatus.CANCELED))
        .isTrue();
    assertThat(
            bookingRepository.existsByTicketPageIdAndPhoneAndStatusNot(
                ticketPageId, "01099998888", BookingStatus.CANCELED))
        .isFalse();
  }

  @Test
  @DisplayName("판매된 수량은 신청 수량의 합이고, 신청이 없으면 0이다")
  void sumsQuantity() {
    assertThat(bookingRepository.sumQuantityExcept(ticketPageId, BookingStatus.CANCELED)).isZero();

    bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01011112222"));
    bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01033334444"));

    assertThat(bookingRepository.sumQuantityExcept(ticketPageId, BookingStatus.CANCELED))
        .isEqualTo(4);
  }

  @Test
  @DisplayName("티켓은 신청별로 발급 순서대로 읽는다")
  void findsTicketsByBooking() {
    Booking booking =
        bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01012345678"));
    Ticket first = ticketRepository.saveAndFlush(Ticket.issue(booking.getId()));
    Ticket second = ticketRepository.saveAndFlush(Ticket.issue(booking.getId()));

    assertThat(ticketRepository.findByBookingIdOrderByIdAsc(booking.getId()))
        .containsExactly(first, second);
  }

  @Test
  @DisplayName("상태별 수량 합을 구한다")
  void sumsQuantityByStatus() {
    // 유료 온라인 2매(입금 대기), 무료 판정이 아니므로 입금 완료는 없다
    bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01011112222"));

    assertThat(
            bookingRepository.sumQuantityByStatusIn(
                ticketPageId, List.of(BookingStatus.PAYMENT_PENDING)))
        .isEqualTo(2);
    assertThat(
            bookingRepository.sumQuantityByStatusIn(
                ticketPageId, List.of(BookingStatus.PAID, BookingStatus.ENTERED)))
        .isZero();
  }

  @Test
  @DisplayName("명단을 상태와 입금자명으로 찾는다")
  void searchesByStatusAndDepositor() {
    bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01011112222"));
    Booking canceled = BookingFixture.booking(ticketPageId, "01033334444");
    canceled.cancel(LocalDateTime.of(2026, 1, 10, 13, 0));
    bookingRepository.saveAndFlush(canceled);

    assertThat(bookingRepository.search(ticketPageId, null, null)).hasSize(2);
    assertThat(bookingRepository.search(ticketPageId, BookingStatus.CANCELED, null)).hasSize(1);
    // BookingFixture 입금자명은 홍길동
    assertThat(bookingRepository.search(ticketPageId, null, "길동")).hasSize(2);
    assertThat(bookingRepository.search(ticketPageId, null, "김철수")).isEmpty();
  }

  @Test
  @DisplayName("상태별 건수를 센다")
  void countsByStatus() {
    bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01011112222"));
    Booking canceled = BookingFixture.booking(ticketPageId, "01033334444");
    canceled.cancel(LocalDateTime.of(2026, 1, 10, 13, 0));
    bookingRepository.saveAndFlush(canceled);

    assertThat(bookingRepository.countByStatus(ticketPageId))
        .extracting(
            BookingRepository.StatusCount::getStatus, BookingRepository.StatusCount::getCount)
        .containsExactlyInAnyOrder(
            tuple(BookingStatus.PAYMENT_PENDING, 1L), tuple(BookingStatus.CANCELED, 1L));
  }

  private Booking invitedBooking(Long invitedBandId, String phone) {
    return Booking.builder()
        .ticketPageId(ticketPageId)
        .name("홍길동")
        .phone(phone)
        .passwordHash(BookingFixture.PASSWORD_HASH)
        .depositorName("홍길동")
        .quantity(2)
        .price(15000)
        .invitedBandId(invitedBandId)
        .payType(BookingPayType.ONLINE)
        .appliedAt(LocalDateTime.of(2026, 1, 10, 12, 0))
        .build();
  }

  @Test
  @DisplayName("입금 확인 금액과 입금 확인 뒤 취소된 금액을 초대 밴드별로 더한다")
  void sumsByInvitedBand() {
    LocalDateTime now = LocalDateTime.of(2026, 1, 10, 13, 0);
    Booking paidToBand = invitedBooking(3L, "01011110001");
    paidToBand.confirmPayment(1L, now);
    Booking paidNone = invitedBooking(null, "01011110002");
    paidNone.confirmPayment(1L, now);
    final Booking pending = invitedBooking(3L, "01011110003");
    Booking refund = invitedBooking(3L, "01011110004");
    refund.confirmPayment(1L, now);
    refund.cancel(now);
    Booking canceledBeforePaid = invitedBooking(3L, "01011110005");
    canceledBeforePaid.cancel(now);
    bookingRepository.saveAllAndFlush(
        List.of(paidToBand, paidNone, pending, refund, canceledBeforePaid));

    assertThat(
            bookingRepository.sumByInvitedBand(
                ticketPageId, List.of(BookingStatus.PAID, BookingStatus.ENTERED)))
        .extracting(
            BookingRepository.BandSum::getBandId,
            BookingRepository.BandSum::getQuantity,
            BookingRepository.BandSum::getAmount)
        .containsExactlyInAnyOrder(tuple(3L, 2L, 30000L), tuple(null, 2L, 30000L));
    // 입금 대기에서 취소된 건은 빠진다
    assertThat(
            bookingRepository.sumPaidThenCanceledByInvitedBand(
                ticketPageId, BookingStatus.CANCELED))
        .extracting(
            BookingRepository.BandSum::getBandId,
            BookingRepository.BandSum::getQuantity,
            BookingRepository.BandSum::getAmount)
        .containsExactly(tuple(3L, 2L, 30000L));
  }

  @Test
  @DisplayName("QR 값으로 티켓을 찾는다")
  void findsTicketByQrToken() {
    Long bookingId =
        bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01011112222")).getId();
    Ticket ticket = ticketRepository.saveAndFlush(Ticket.issue(bookingId));

    assertThat(ticketRepository.findByQrToken(ticket.getQrToken()))
        .get()
        .extracting(Ticket::getId)
        .isEqualTo(ticket.getId());
    assertThat(ticketRepository.findByQrToken("unknown")).isEmpty();
  }

  @Test
  @DisplayName("여러 신청의 QR을 한 번에 찾는다")
  void findsTicketsByBookings() {
    Long first =
        bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01011112222")).getId();
    Long second =
        bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01033334444")).getId();
    ticketRepository.saveAllAndFlush(
        List.of(Ticket.issue(first), Ticket.issue(first), Ticket.issue(second)));

    assertThat(ticketRepository.findByBookingIdIn(List.of(first, second))).hasSize(3);
  }

  @Test
  @DisplayName("페이지에서 입장 처리된 QR 수를 센다")
  void countsEnteredTickets() {
    Long bookingId =
        bookingRepository.saveAndFlush(BookingFixture.booking(ticketPageId, "01011112222")).getId();
    Ticket entered = Ticket.issue(bookingId);
    entered.enter(1L, LocalDateTime.of(2026, 2, 1, 18, 30));
    ticketRepository.saveAllAndFlush(List.of(entered, Ticket.issue(bookingId)));

    assertThat(ticketRepository.countEnteredByTicketPageId(ticketPageId)).isEqualTo(1);
  }
}
