package com.ject.highfive.entry.dto;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

// 입장 처리 결과 (#45, #46): 이름, 번호 뒷자리, 수량, 남은 입장 인원, 초대 밴드, 상태
public record EntryResponse(
    Long bookingId,
    String name,
    @Schema(description = "휴대폰 번호 뒷자리 4개", example = "5678") String phoneLast4,
    int quantity,
    @Schema(description = "아직 입장하지 않은 인원") int remainingCount,
    @Schema(description = "null이면 '초대 선택 안함'", nullable = true) String invitedBandName,
    BookingStatus status,
    LocalDateTime enteredAt) {

  public static EntryResponse of(
      Booking booking, int remainingCount, String invitedBandName, LocalDateTime enteredAt) {
    String phone = booking.getPhone();
    return new EntryResponse(
        booking.getId(),
        booking.getName(),
        phone.substring(phone.length() - 4),
        booking.getQuantity(),
        remainingCount,
        invitedBandName,
        booking.getStatus(),
        enteredAt);
  }
}
