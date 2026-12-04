package com.ject.highfive.booking.dto;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingPayType;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.ticket.dto.TicketPageResponse;
import com.ject.highfive.ticket.entity.TicketPage;
import io.swagger.v3.oas.annotations.media.Schema;

// 신청 완료와 입금 안내 (#37). 입금 계좌는 입금 대기(온라인 유료)일 때만 준다
public record BookingCreateResponse(
    Long bookingId,
    @Schema(description = "PAYMENT_PENDING(입금 대기), ONSITE(현장), PAID(무료 공연)") BookingStatus status,
    BookingPayType payType,
    boolean free,
    @Schema(description = "입금할 금액(가격 x 수량). 무료는 0") int amount,
    String depositorName,
    @Schema(description = "입금 계좌. 입금 대기일 때만 있고 현장·무료는 null", nullable = true)
        TicketPageResponse.Account account,
    Summary summary) {

  public static BookingCreateResponse of(
      Booking booking, TicketPage page, String concertTitle, String invitedBandName) {
    TicketPageResponse.Account account =
        booking.getStatus() == BookingStatus.PAYMENT_PENDING
            ? new TicketPageResponse.Account(
                page.getBankName(), page.getAccountNumber(), page.getAccountHolder())
            : null;
    return new BookingCreateResponse(
        booking.getId(),
        booking.getStatus(),
        booking.getPayType(),
        page.isFree(),
        booking.getAmount(),
        booking.getDepositorName(),
        account,
        new Summary(
            concertTitle,
            booking.getQuantity(),
            invitedBandName,
            booking.getName(),
            booking.getPhone()));
  }

  // 신청 내역: 공연, 수량, 초대 밴드, 예매자(이름, 연락처)
  public record Summary(
      String concertTitle,
      int quantity,
      @Schema(description = "초대 밴드 이름. null이면 선택 안함", nullable = true) String invitedBandName,
      String name,
      @Schema(description = "숫자만 (01012345678)") String phone) {}
}
