package com.ject.highfive.booking.controller;

import com.ject.highfive.booking.dto.BookingCreateRequest;
import com.ject.highfive.booking.dto.BookingCreateResponse;
import com.ject.highfive.booking.dto.MyTicketRequest;
import com.ject.highfive.booking.dto.MyTicketResponse;
import com.ject.highfive.booking.dto.PublicTicketPageResponse;
import com.ject.highfive.booking.service.BookingService;
import com.ject.highfive.booking.service.MyTicketService;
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
  private final MyTicketService myTicketService;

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

  @Operation(
      summary = "내 티켓 조회",
      description =
          "휴대폰 번호와 비밀번호로 내 티켓을 본다. 비밀번호가 URL에 남지 않게 POST로 보낸다.\n\n"
              + "진행 중인 신청을, 없으면 가장 최근에 취소한 신청을 준다. "
              + "입금 대기는 입금 계좌를, 입금 완료·현장·입장은 1매당 QR을 준다.\n\n"
              + "에러: COMMON_004(형식), TICKET_001(페이지 없음), "
              + "BOOKING_006(예매 기록 없음), BOOKING_007(번호 또는 비밀번호 불일치), "
              + "BOOKING_022(5번 틀려 30분 잠금)")
  @PostMapping("/my-ticket")
  public ApiResponse<MyTicketResponse> getMyTicket(
      @Parameter(description = "신청 링크의 slug") @PathVariable String slug,
      @RequestBody @Valid MyTicketRequest request) {
    return ApiResponse.success(myTicketService.get(slug, request));
  }

  @Operation(
      summary = "내 티켓 취소",
      description =
          "관객이 번호와 비밀번호로 신청을 취소한다. 수량이 2매 이상이어도 전체를 취소한다.\n\n"
              + "입금 대기는 '입금 확인 필요', 입금 완료(유료)는 '환불 필요', "
              + "무료·현장은 '취소 완료'로 관리 화면 취소 필터에 들어간다. "
              + "취소하면 QR이 꺼지고 남은 수량이 돌아온다.\n\n"
              + "응답이 PAYMENT_PENDING에서 바뀐 경우 '신청이 취소되었어요, 환불할 금액이 없어요', "
              + "refund가 IN_PROGRESS면 '티켓이 취소되었어요'와 주최 측 연락처를 보여 준다.\n\n"
              + "에러: TICKET_001, BOOKING_006, BOOKING_007, "
              + "BOOKING_008(입장했거나 이미 취소함), BOOKING_009(취소 마감 지남)"
              + "BOOKING_006(예매 기록 없음), BOOKING_007(번호 또는 비밀번호 불일치), "
              + "BOOKING_022(5번 틀려 30분 잠금)")
  @PostMapping("/my-ticket/cancel")
  public ApiResponse<MyTicketResponse> cancelMyTicket(
      @Parameter(description = "신청 링크의 slug") @PathVariable String slug,
      @RequestBody @Valid MyTicketRequest request) {
    return ApiResponse.success(myTicketService.cancel(slug, request));
  }
}
