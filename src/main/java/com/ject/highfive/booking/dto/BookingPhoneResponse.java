package com.ject.highfive.booking.dto;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingStatus;
import io.swagger.v3.oas.annotations.media.Schema;

// 더보기 "번호 보기" 시트 (#40, #56): 이름, 신청 정보, 전체 번호
public record BookingPhoneResponse(
    Long bookingId,
    String name,
    @Schema(description = "숫자만 (01012345678)") String phone,
    int quantity,
    String depositorName,
    BookingStatus status) {

  public static BookingPhoneResponse from(Booking booking) {
    return new BookingPhoneResponse(
        booking.getId(),
        booking.getName(),
        booking.getPhone(),
        booking.getQuantity(),
        booking.getDepositorName(),
        booking.getStatus());
  }
}
