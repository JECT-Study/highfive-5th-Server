package com.ject.highfive.booking.controller;

import com.ject.highfive.booking.dto.BookingConfirmRequest;
import com.ject.highfive.booking.dto.BookingConfirmResponse;
import com.ject.highfive.booking.dto.BookingListResponse;
import com.ject.highfive.booking.dto.BookingPhoneResponse;
import com.ject.highfive.booking.dto.SalesSummaryResponse;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.service.BookingManageService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관객 명단", description = "티켓관리 탭의 관객 명단·입금 확인·취소 처리")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/concerts/{concertId}/ticket-page/bookings")
public class BookingManageController {

  private final BookingManageService bookingManageService;

  @Operation(
      summary = "관객 명단 조회",
      description =
          "참여 팀 멤버가 관객 명단을 본다. 상태 필터와 입금자명 검색을 함께 쓸 수 있고, 둘 다 비우면 전체.\n\n"
              + "counts는 필터와 관계없이 상태별 전체 건수. 번호는 뒷자리 4개만 준다.\n\n"
              + "canManagePayment가 false면 입금 확인·확인 취소·처리 상태 버튼을 비활성화하고, "
              + "canViewPhone이 false면 더보기 버튼을 숨긴다.\n\n"
              + "에러: CONCERT_001(공연 없음), AUTH_005(참여 팀 멤버가 아님), TICKET_001(페이지 없음)")
  @GetMapping
  public ApiResponse<BookingListResponse> list(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @Parameter(description = "상태 필터. 비우면 전체") @RequestParam(required = false)
          BookingStatus status,
      @Parameter(description = "입금자명 검색어") @RequestParam(required = false) String keyword) {
    return ApiResponse.success(bookingManageService.list(concertId, userId, status, keyword));
  }

  @Operation(
      summary = "관객 전체 번호 보기",
      description =
          "더보기의 '번호 보기' 시트. 참여 팀 대표자와 계좌 주인만 볼 수 있다.\n\n"
              + "에러: CONCERT_001, AUTH_005(참여 팀 멤버가 아니거나 권한 없음), TICKET_001, "
              + "BOOKING_006(이 공연의 신청이 아님)")
  @GetMapping("/{bookingId}/phone")
  public ApiResponse<BookingPhoneResponse> getPhone(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @PathVariable Long bookingId) {
    return ApiResponse.success(bookingManageService.getPhone(concertId, userId, bookingId));
  }

  @Operation(
      summary = "입금 확인 (단건·일괄)",
      description =
          "계좌 주인이 입금 대기 건을 입금 완료로 바꾼다. 확인하면 관객 QR이 수량만큼 발급된다. "
              + "bookingIds가 1개면 단건, 여러 개면 일괄이고, 하나라도 안 되면 전부 거절한다.\n\n"
              + "현장 신청 건은 입금 확인 대상이 아니다. 입장하면 확인된다.\n\n"
              + "에러: COMMON_004(빈 목록), CONCERT_001, AUTH_005(참여 팀 멤버·계좌 주인이 아님), "
              + "TICKET_001, BOOKING_006(이 공연의 신청이 아님), BOOKING_010(입금 대기가 아님)")
  @PostMapping("/confirm")
  public ApiResponse<BookingConfirmResponse> confirm(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @RequestBody @Valid BookingConfirmRequest request) {
    return ApiResponse.success(bookingManageService.confirm(concertId, userId, request));
  }

  @Operation(
      summary = "확인 취소",
      description =
          "계좌 주인이 잘못 처리한 입금 확인을 입금 대기로 되돌린다. 발급된 QR은 지워진다.\n\n"
              + "에러: CONCERT_001, AUTH_005(계좌 주인이 아님), TICKET_001, BOOKING_006, "
              + "BOOKING_011(입금 확인 상태가 아님), BOOKING_012(입장한 신청)")
  @PostMapping("/{bookingId}/revert-payment")
  public ApiResponse<Map<String, Object>> revertPayment(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @PathVariable Long bookingId) {
    bookingManageService.revertPayment(concertId, userId, bookingId);
    return ApiResponse.success();
  }

  @Operation(
      summary = "취소 건 처리 상태를 취소 완료로",
      description =
          "계좌 주인이 환불 필요·입금 확인 필요 태그를 눌러 취소 완료로 바꾼다. 되돌릴 수 없다.\n\n"
              + "에러: CONCERT_001, AUTH_005(계좌 주인이 아님), TICKET_001, BOOKING_006, "
              + "BOOKING_013(처리할 취소 건이 아님)")
  @PostMapping("/{bookingId}/cancel-done")
  public ApiResponse<Map<String, Object>> completeCancel(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @PathVariable Long bookingId) {
    bookingManageService.completeCancel(concertId, userId, bookingId);
    return ApiResponse.success();
  }

  @Operation(
      summary = "팀별 집계",
      description =
          "티켓관리 탭 맨 위 금액 카드. 입금 확인(입금 완료·입장) 금액을 전체 팀, 참여 밴드별, "
              + "선택 안함으로 한 번에 준다. 전체는 밴드별과 선택 안함을 더한 값이다.\n\n"
              + "canceledQuantity·canceledAmount로 '취소 n매(금액)는 금액에서 빠져요'를 보여 준다. "
              + "입금 확인 뒤 취소된 건만 센다.\n\n"
              + "에러: CONCERT_001, AUTH_005(참여 팀 멤버가 아님), TICKET_001")
  @GetMapping("/summary")
  public ApiResponse<SalesSummaryResponse> summary(
      @AuthenticationPrincipal Long userId, @PathVariable Long concertId) {
    return ApiResponse.success(bookingManageService.summary(concertId, userId));
  }
}
