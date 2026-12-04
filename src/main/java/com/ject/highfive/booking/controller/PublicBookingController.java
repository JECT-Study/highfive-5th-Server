package com.ject.highfive.booking.controller;

import com.ject.highfive.booking.dto.BookingCreateRequest;
import com.ject.highfive.booking.dto.BookingCreateResponse;
import com.ject.highfive.booking.dto.PublicTicketPageResponse;
import com.ject.highfive.booking.service.BookingService;
import com.ject.highfive.booking.service.PublicTicketPageService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// 로그인 없이 부르는 관객 API. /api/v1/public/**는 SecurityConfig에서 공개 경로다
@Tag(name = "관객 티켓 신청", description = "로그인 없이 링크로 들어온 관객의 공연 페이지·신청")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/public/ticket-pages/{slug}")
public class PublicBookingController {

  private final PublicTicketPageService publicTicketPageService;
  private final BookingService bookingService;

  @Operation(
      summary = "관객 공연 페이지 조회",
      description =
          "관객이 신청 링크로 들어와 공연 정보, 티켓 가격, 출연 순서와 셋리스트, 문의처를 본다. "
              + "로그인이 필요 없다. 입금 계좌는 신청 완료 응답에서만 준다.\n\n"
              + "status가 PAUSED면 '지금은 신청을 잠시 멈췄어요', "
              + "CLOSED면 '신청이 마감됐어요'를 보여 주고 신청 버튼을 비활성화한다.\n\n"
              + "에러: TICKET_001(없는 링크이거나 다시 만들기 전의 링크)")
  @GetMapping
  public ApiResponse<PublicTicketPageResponse> get(
      @Parameter(description = "신청 링크의 slug") @PathVariable String slug) {
    return ApiResponse.success(publicTicketPageService.get(slug));
  }

  @Operation(
      summary = "티켓 신청",
      description =
          "관객이 로그인 없이 티켓을 신청한다. 비밀번호는 숫자 4자리로 해시만 저장한다.\n\n"
              + "온라인 유료는 입금 대기(PAYMENT_PENDING)와 입금 계좌를, "
              + "현장 결제는 현장(ONSITE)을, 무료 공연은 바로 입금 완료(PAID)를 돌려준다. "
              + "현장·무료는 QR이 바로 발급된다.\n\n"
              + "에러: COMMON_004(필수값·형식·개인정보 동의), BOOKING_004(비밀번호 확인 불일치), "
              + "TICKET_001(페이지 없음), BOOKING_001(일시중지·마감), "
              + "BOOKING_005(출연 밴드가 아님), BOOKING_003(같은 번호로 이미 신청), "
              + "BOOKING_002(남은 수량 초과)")
  @PostMapping("/bookings")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<BookingCreateResponse> apply(
      @Parameter(description = "신청 링크의 slug") @PathVariable String slug,
      @RequestBody @Valid BookingCreateRequest request) {
    return ApiResponse.success(bookingService.apply(slug, request));
  }
}
