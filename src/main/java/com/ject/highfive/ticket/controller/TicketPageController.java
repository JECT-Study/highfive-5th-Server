package com.ject.highfive.ticket.controller;

import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.ticket.dto.AccountOwnerCandidatesResponse;
import com.ject.highfive.ticket.dto.AccountOwnerChangeRequest;
import com.ject.highfive.ticket.dto.AccountOwnerResponse;
import com.ject.highfive.ticket.dto.TicketPageCreateRequest;
import com.ject.highfive.ticket.dto.TicketPageCreateResponse;
import com.ject.highfive.ticket.dto.TicketPageResponse;
import com.ject.highfive.ticket.service.TicketPageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "티켓 신청 페이지", description = "합동공연 티켓관리 탭의 신청 페이지 생성·조회")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/concerts/{concertId}/ticket-page")
public class TicketPageController {

  private final TicketPageService ticketPageService;

  @Operation(
      summary = "티켓 신청 페이지 생성",
      description =
          "주최 대표자가 티켓 정보를 입력해 관객용 신청 페이지를 만든다. 만들면 공연이 판매 중이 된다.\n\n"
              + "이미 페이지가 있으면 새로 만들지 않고 기존 페이지를 200으로 돌려준다(created=false). 새로 만들면 201.\n\n"
              + "에러: COMMON_004(필수값·형식·환불 규정 미확인), TICKET_004(문의 채널 없음), "
              + "CONCERT_001(공연 없음), AUTH_005(주최 대표자가 아님), TICKET_002(공연 날짜·시작 시간 미정), "
              + "TICKET_003(이미 시작한 공연), TICKET_005·006(취소 마감 범위)")
  @PostMapping
  public ResponseEntity<ApiResponse<TicketPageCreateResponse>> create(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @RequestBody @Valid TicketPageCreateRequest request) {
    TicketPageCreateResponse response = ticketPageService.create(concertId, userId, request);
    HttpStatus status = response.created() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(status).body(ApiResponse.success(response));
  }

  @Operation(
      summary = "티켓 신청 페이지 조회(티켓관리 탭)",
      description =
          "참여 팀 멤버가 티켓관리 탭과 판매 카드에서 본다. 공연 시작이 지났으면 status는 CLOSED.\n\n"
              + "에러: CONCERT_001(공연 없음), AUTH_005(참여 팀 멤버가 아님), "
              + "TICKET_001(아직 페이지를 만들지 않음: '아직 티켓을 열지 않았어요' 화면)\n\n"
              + "**appliedCount·paidCount는 신청 기능(JECT-103) 전까지 항상 0**")
  @GetMapping
  public ApiResponse<TicketPageResponse> get(
      @AuthenticationPrincipal Long userId, @PathVariable Long concertId) {
    return ApiResponse.success(ticketPageService.get(concertId, userId));
  }

  @Operation(
      summary = "신청 일시중지",
      description =
          "주최 대표자가 판매 중인 신청을 잠시 멈춘다. 관객 페이지는 신청 버튼이 비활성화된다.\n\n"
              + "에러: CONCERT_001, AUTH_005(주최 대표자가 아님), TICKET_001(페이지 없음), "
              + "TICKET_007(판매 중이 아님. 공연 시작이 지나 자동 마감된 경우 포함)")
  @PostMapping("/pause")
  public ApiResponse<Map<String, Object>> pause(
      @AuthenticationPrincipal Long userId, @PathVariable Long concertId) {
    ticketPageService.pause(concertId, userId);
    return ApiResponse.success();
  }

  @Operation(
      summary = "신청 재개",
      description =
          "일시중지한 신청을 다시 연다.\n\n" + "에러: CONCERT_001, AUTH_005, TICKET_001, TICKET_007(일시중지가 아님)")
  @PostMapping("/resume")
  public ApiResponse<Map<String, Object>> resume(
      @AuthenticationPrincipal Long userId, @PathVariable Long concertId) {
    ticketPageService.resume(concertId, userId);
    return ApiResponse.success();
  }

  @Operation(
      summary = "신청 마감",
      description =
          "판매 중이거나 일시중지한 신청을 마감한다. 마감 후에는 다시 만들기만 할 수 있다.\n\n"
              + "에러: CONCERT_001, AUTH_005, TICKET_001, TICKET_007(이미 마감)")
  @PostMapping("/close")
  public ApiResponse<Map<String, Object>> close(
      @AuthenticationPrincipal Long userId, @PathVariable Long concertId) {
    ticketPageService.close(concertId, userId);
    return ApiResponse.success();
  }

  @Operation(
      summary = "신청 페이지 다시 만들기",
      description =
          "마감한 페이지를 새 티켓 정보로 다시 만든다. 링크가 새로 생기고 이전 링크로는 페이지가 보이지 않는다. "
              + "공연 정보도 지금 값으로 다시 가져온다. 요청 본문은 생성과 같다.\n\n"
              + "에러: 생성 API와 같음, TICKET_001(페이지 없음), TICKET_007(마감 상태가 아님)")
  @PostMapping("/recreate")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<TicketPageCreateResponse> recreate(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @RequestBody @Valid TicketPageCreateRequest request) {
    return ApiResponse.success(ticketPageService.recreate(concertId, userId, request));
  }

  @Operation(
      summary = "계좌 주인 후보 목록",
      description =
          "주최 대표자가 계좌 주인 변경 시트를 열 때 부른다. 참여 밴드마다 팀원을 보여 준다.\n\n"
              + "에러: CONCERT_001, AUTH_005(주최 대표자가 아님), TICKET_001(페이지 없음)")
  @GetMapping("/account-owner/candidates")
  public ApiResponse<AccountOwnerCandidatesResponse> getAccountOwnerCandidates(
      @AuthenticationPrincipal Long userId, @PathVariable Long concertId) {
    return ApiResponse.success(ticketPageService.getAccountOwnerCandidates(concertId, userId));
  }

  @Operation(
      summary = "계좌 주인 변경",
      description =
          "주최 대표자가 참여 팀 멤버 중 1명을 계좌 주인으로 지정한다. "
              + "바꾸면 온라인 입금 확인 권한이 새 계좌 주인에게 넘어간다. "
              + "응답은 상단 바에 보여 줄 새 계좌 주인이다.\n\n"
              + "에러: COMMON_004(userId 없음), CONCERT_001, AUTH_005(주최 대표자가 아님), "
              + "TICKET_001(페이지 없음), TICKET_008(참여 팀 멤버가 아님)")
  @PutMapping("/account-owner")
  public ApiResponse<AccountOwnerResponse> changeAccountOwner(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long concertId,
      @RequestBody @Valid AccountOwnerChangeRequest request) {
    return ApiResponse.success(ticketPageService.changeAccountOwner(concertId, userId, request));
  }
}
