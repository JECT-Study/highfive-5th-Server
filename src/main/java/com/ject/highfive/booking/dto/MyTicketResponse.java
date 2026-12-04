package com.ject.highfive.booking.dto;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.entity.BookingPayType;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.dto.TicketPageResponse;
import com.ject.highfive.ticket.entity.TicketPage;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

// 내 티켓 (#38). 진행 중인 신청, 없으면 가장 최근에 취소한 신청을 보여 준다
public record MyTicketResponse(
    Long bookingId,
    @Schema(description = "PAYMENT_PENDING, PAID, ONSITE, ENTERED, CANCELED") BookingStatus status,
    BookingPayType payType,
    boolean free,
    int quantity,
    @Schema(description = "가격 x 수량. 무료는 0") int amount,
    String depositorName,
    @Schema(description = "입금 계좌. 입금 대기일 때만 있다", nullable = true)
        TicketPageResponse.Account account,
    Concert concert,
    @Schema(description = "1매당 QR 1개. 입금 완료·현장·입장만 있고 입금 대기·취소는 빈 목록") List<Qr> tickets,
    @Schema(description = "입장한 인원") int enteredCount,
    LocalDateTime cancelDeadline,
    @Schema(description = "REFUND(취소/환불하기), CANCEL(신청 취소), NONE(버튼 숨김)")
        MyTicketCancelAction cancelAction,
    @Schema(description = "true면 취소 버튼을 비활성화하고 주최 측 문의를 안내한다") boolean cancelDeadlinePassed,
    @Schema(nullable = true) LocalDateTime canceledAt,
    @Schema(description = "IN_PROGRESS(환불 처리 중), DONE(환불 완료). 환불이 없으면 null", nullable = true)
        Refund refund,
    TicketPageResponse.Contact contact) {

  public static MyTicketResponse of(
      Booking booking,
      TicketPage page,
      ConcertSnapshot concert,
      List<Ticket> tickets,
      LocalDateTime now) {
    TicketPageResponse.Account account =
        booking.getStatus() == BookingStatus.PAYMENT_PENDING
            ? new TicketPageResponse.Account(
                page.getBankName(), page.getAccountNumber(), page.getAccountHolder())
            : null;
    // 취소되면 QR을 숨긴다 (#42)
    List<Qr> qrs = booking.hasTickets() ? tickets.stream().map(Qr::from).toList() : List.of();
    int enteredCount = (int) tickets.stream().filter(Ticket::isEntered).count();
    return new MyTicketResponse(
        booking.getId(),
        booking.getStatus(),
        booking.getPayType(),
        page.isFree(),
        booking.getQuantity(),
        booking.getAmount(),
        booking.getDepositorName(),
        account,
        new Concert(concert.title(), concert.performDate(), concert.startTime(), concert.place()),
        qrs,
        enteredCount,
        page.getCancelDeadline(),
        MyTicketCancelAction.of(booking, tickets),
        now.isAfter(page.getCancelDeadline()),
        booking.getCanceledAt(),
        Refund.of(booking),
        new TicketPageResponse.Contact(page.getContactPhone(), page.getContactLink()));
  }

  public record Concert(String title, LocalDate performDate, LocalTime startTime, String place) {}

  public record Qr(
      String qrToken,
      @Schema(description = "true면 흐리게 보여 준다") boolean entered,
      @Schema(nullable = true) LocalDateTime enteredAt) {

    static Qr from(Ticket ticket) {
      return new Qr(ticket.getQrToken(), ticket.isEntered(), ticket.getEnteredAt());
    }
  }

  // 관리 화면 처리 상태(#42)를 관객 화면 문구로: 환불 필요 → 환불 처리 중, 취소 완료 → 환불 완료
  public enum Refund {
    IN_PROGRESS,
    DONE;

    static Refund of(Booking booking) {
      if (booking.getCancelState() == BookingCancelState.REFUND_NEEDED) {
        return IN_PROGRESS;
      }
      // 입금 확인된 유료 건이 취소 완료되면 환불을 마친 것이다
      boolean wasPaid = booking.getPaidAt() != null && booking.getAmount() > 0;
      if (booking.getCancelState() == BookingCancelState.CANCEL_DONE && wasPaid) {
        return DONE;
      }
      return null;
    }
  }
}
