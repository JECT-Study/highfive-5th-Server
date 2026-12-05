package com.ject.highfive.entry.controller;

import com.ject.highfive.entry.dto.EntryResponse;
import com.ject.highfive.entry.dto.EntryScanRequest;
import com.ject.highfive.entry.dto.EntrySearchResponse;
import com.ject.highfive.entry.dto.EntryStatusResponse;
import com.ject.highfive.entry.service.EntryService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "현장 입장", description = "QR 스캔 입장·이름 검색 입장·입장 현황")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/concerts/{concertId}/entry")
public class EntryController {

  private final EntryService entryService;

  @Operation(
      summary = "QR 스캔 입장",
      description =
          "참여 팀 멤버가 관객 QR을 스캔하면 1명 입장 처리하고 입장 시각을 기록한다. 1매당 QR 1개.\n\n"
              + "처음 1명이 들어오면 신청이 입장 완료(ENTERED)가 되고, 현장 신청은 이때 입금도 확인된다. "
              + "응답의 remainingCount로 남은 입장 인원을 보여 준다.\n\n"
              + "에러: CONCERT_001, AUTH_005(참여 팀 멤버가 아님), TICKET_001, ENTRY_001(모르는 QR), "
              + "ENTRY_002(다른 공연 QR), ENTRY_003(입금 대기·취소), ENTRY_004(이미 입장한 QR)")
  @PostMapping("/scan")
  public ApiResponse<EntryResponse> scan(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @RequestBody @Valid EntryScanRequest request) {
    return ApiResponse.success(entryService.scan(concertId, userId, request));
  }

  @Operation(
      summary = "이름 검색",
      description =
          "QR이 안 될 때 입금자명 일부로 관객을 찾는다. 상태와 관계없이 모두 보여 주고, "
              + "동명이인은 번호 뒷자리로 구분한다. 결과가 없거나 검색어가 비면 빈 목록.\n\n"
              + "에러: CONCERT_001, AUTH_005(참여 팀 멤버가 아님), TICKET_001")
  @GetMapping("/search")
  public ApiResponse<EntrySearchResponse> search(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @Parameter(description = "입금자명") @RequestParam(required = false) String depositorName) {
    return ApiResponse.success(entryService.search(concertId, userId, depositorName));
  }

  @Operation(
      summary = "이름 검색 입장",
      description =
          "검색 결과에서 고른 신청의 1명을 입장 처리한다. 결과는 QR 스캔 입장과 같다.\n\n"
              + "에러: CONCERT_001, AUTH_005, TICKET_001, BOOKING_006(이 공연의 신청이 아님), "
              + "ENTRY_003(입금 대기·취소), ENTRY_005(모두 입장함)")
  @PostMapping("/bookings/{bookingId}")
  public ApiResponse<EntryResponse> enterByBooking(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @PathVariable Long bookingId) {
    return ApiResponse.success(entryService.enterByBooking(concertId, userId, bookingId));
  }

  @Operation(
      summary = "입장 현황",
      description =
          "티켓관리 탭에서 입금 확인 인원 대비 입장 인원을 본다. 모두 매수(사람 수) 기준.\n\n"
              + "실시간 갱신은 화면이 주기적으로 다시 불러서 한다. "
              + "overLimit가 true면 판매 한도 초과 입장 경고를 보여 준다.\n\n"
              + "에러: CONCERT_001, AUTH_005(참여 팀 멤버가 아님), TICKET_001")
  @GetMapping("/status")
  public ApiResponse<EntryStatusResponse> status(
      @AuthenticationPrincipal Long userId, @PathVariable Long concertId) {
    return ApiResponse.success(entryService.status(concertId, userId));
  }
}
