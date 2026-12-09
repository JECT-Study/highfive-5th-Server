package com.ject.highfive.booking.dto;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.entity.BookingPayType;
import com.ject.highfive.booking.entity.BookingStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

// 관객 명단 (#40). 번호는 뒷자리 4개만 준다. 전체 번호는 권한을 확인하는 별도 API로 (#56)
public record BookingListResponse(
    @Schema(description = "상태별 건수. 필터 칩과 명단 위 건수에 쓴다") Map<BookingStatus, Long> counts,
    @Schema(description = "입금 확인·확인 취소·처리 상태 변경 버튼을 누를 수 있는지 (계좌 주인)") boolean canManagePayment,
    @Schema(description = "더보기(전체 번호 보기) 버튼을 보여 줄지 (참여 팀 대표자·계좌 주인)") boolean canViewPhone,
    List<Item> bookings) {

  public static BookingListResponse of(
      Map<BookingStatus, Long> counts,
      boolean canManagePayment,
      boolean canViewPhone,
      List<Booking> bookings,
      Map<Long, String> bandNames) {
    return new BookingListResponse(
        counts,
        canManagePayment,
        canViewPhone,
        bookings.stream().map(booking -> Item.of(booking, bandNames)).toList());
  }

  @Schema(name = "BookingListResponseItem")
  public record Item(
      Long bookingId,
      String name,
      @Schema(description = "휴대폰 번호 뒷자리 4개", example = "5678") String phoneLast4,
      BookingStatus status,
      int quantity,
      String depositorName,
      @Schema(nullable = true) Long invitedBandId,
      @Schema(description = "null이면 '초대 선택 안함'", nullable = true) String invitedBandName,
      @Schema(description = "입금액(가격 x 수량)") int amount,
      LocalDateTime appliedAt,
      @Schema(description = "입금 완료 일자. 환불 팝업에 쓴다", nullable = true) LocalDateTime paidAt,
      @Schema(description = "신청 경로: ONLINE(온라인), ONSITE(현장)") BookingPayType payType,
      @Schema(description = "취소 일자. 취소 건만", nullable = true) LocalDateTime canceledAt,
      @Schema(
              description = "처리 상태 태그. 취소 건만: REFUND_NEEDED, PAYMENT_CHECK_NEEDED, CANCEL_DONE",
              nullable = true)
          BookingCancelState cancelState) {

    static Item of(Booking booking, Map<Long, String> bandNames) {
      String phone = booking.getPhone();
      return new Item(
          booking.getId(),
          booking.getName(),
          phone.substring(phone.length() - 4),
          booking.getStatus(),
          booking.getQuantity(),
          booking.getDepositorName(),
          booking.getInvitedBandId(),
          bandNames.get(booking.getInvitedBandId()),
          booking.getAmount(),
          booking.getCreatedAt(),
          booking.getPaidAt(),
          booking.getPayType(),
          booking.getCanceledAt(),
          booking.getCancelState());
    }
  }
}
