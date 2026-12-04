package com.ject.highfive.booking.controller;

import com.ject.highfive.booking.dto.BookingListResponse;
import com.ject.highfive.booking.dto.BookingPhoneResponse;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.service.BookingManageService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
}
