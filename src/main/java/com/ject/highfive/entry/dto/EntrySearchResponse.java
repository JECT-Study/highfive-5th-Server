package com.ject.highfive.entry.dto;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.entity.BookingStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

// 이름 검색 입장 (#46). 동명이인은 번호 뒷자리로 구분한다. 결과가 없으면 빈 목록
public record EntrySearchResponse(List<Item> bookings) {

  public static EntrySearchResponse of(
      List<Booking> bookings, Map<Long, Long> remainingCounts, Map<Long, String> bandNames) {
    return new EntrySearchResponse(
        bookings.stream()
            .map(
                booking ->
                    Item.of(
                        booking,
                        remainingCounts.getOrDefault(booking.getId(), 0L).intValue(),
                        bandNames.get(booking.getInvitedBandId())))
            .toList());
  }

  @Schema(name = "EntrySearchResponseItem")
  public record Item(
      Long bookingId,
      String name,
      String depositorName,
      @Schema(description = "휴대폰 번호 뒷자리 4개", example = "5678") String phoneLast4,
      int quantity,
      @Schema(description = "아직 입장하지 않은 인원. 입금 완료·현장·입장 완료일 때만 의미가 있다") int remainingCount,
      @Schema(description = "PAYMENT_PENDING, PAID, ONSITE, ENTERED, CANCELED")
          BookingStatus status,
      @Schema(
              description = "취소 건만: REFUND_NEEDED, PAYMENT_CHECK_NEEDED, CANCEL_DONE",
              nullable = true)
          BookingCancelState cancelState,
      @Schema(description = "null이면 '초대 선택 안함'", nullable = true) String invitedBandName) {

    static Item of(Booking booking, int remainingCount, String invitedBandName) {
      String phone = booking.getPhone();
      return new Item(
          booking.getId(),
          booking.getName(),
          booking.getDepositorName(),
          phone.substring(phone.length() - 4),
          booking.getQuantity(),
          remainingCount,
          booking.getStatus(),
          booking.getCancelState(),
          invitedBandName);
    }
  }
}
