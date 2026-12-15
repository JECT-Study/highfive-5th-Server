package com.ject.highfive.chat.controller;

import com.ject.highfive.chat.dto.BandInquiryCreateRequest;
import com.ject.highfive.chat.dto.ChatMessageListResponse;
import com.ject.highfive.chat.dto.ChatMessageResponse;
import com.ject.highfive.chat.dto.ChatMessageSendRequest;
import com.ject.highfive.chat.dto.ChatNotificationRequest;
import com.ject.highfive.chat.dto.ChatReadRequest;
import com.ject.highfive.chat.dto.ChatRoomDetailResponse;
import com.ject.highfive.chat.dto.ChatRoomSummaryResponse;
import com.ject.highfive.chat.dto.ChatRoomTab;
import com.ject.highfive.chat.dto.InquiryCreateRequest;
import com.ject.highfive.chat.dto.InquiryCreateResponse;
import com.ject.highfive.chat.service.ChatBlockService;
import com.ject.highfive.chat.service.ChatInquiryAnswerService;
import com.ject.highfive.chat.service.ChatMessageService;
import com.ject.highfive.chat.service.ChatRoomReportService;
import com.ject.highfive.chat.service.ChatRoomService;
import com.ject.highfive.chat.service.ChatRoomUserStateService;
import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.report.dto.ReportCreateRequest;
import com.ject.highfive.report.dto.ReportCreateResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "채팅", description = "문의 채팅방 만들기·상세, 메시지 보내기·조회, 읽음 처리, 문의 수락·거절")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/chat-rooms")
public class ChatRoomController {

  private static final int DEFAULT_MESSAGE_PAGE_SIZE = 30;
  private static final int MAX_MESSAGE_PAGE_SIZE = 100;
  private static final int DEFAULT_ROOM_PAGE_SIZE = 20;
  private static final int MAX_ROOM_PAGE_SIZE = 100;

  private final ChatRoomService chatRoomService;
  private final ChatMessageService chatMessageService;
  private final ChatInquiryAnswerService chatInquiryAnswerService;
  private final ChatRoomUserStateService chatReadService;
  private final ChatRoomUserStateService chatRoomUserStateService;
  private final ChatRoomReportService chatRoomReportService;
  private final ChatBlockService chatBlockService;

  @Operation(
      summary = "공고 문의하기",
      description =
          "공고를 올린 밴드와 문의하는 밴드의 채팅방을 만든다. 이미 문의한 공고면 기존 방을 돌려준다.\n\n"
              + "- 새로 만들면 201, 기존 방이면 200 (data.created로도 구분)\n"
              + "- bandId는 내가 대표자인 밴드여야 한다\n\n"
              + "에러: AUTH_005(대표자가 아닌 밴드), RECRUIT_001(없는 공고), CHAT_002(우리 밴드 공고), "
              + "CHAT_004(마감된 공고), CHAT_006(동시에 같은 문의, 다시 요청하면 기존 방)")
  @PostMapping("/inquiries")
  public ResponseEntity<ApiResponse<InquiryCreateResponse>> createInquiry(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid InquiryCreateRequest request) {
    InquiryCreateResponse response = chatRoomService.createInquiry(userId, request);
    HttpStatus status = response.created() ? HttpStatus.CREATED : HttpStatus.OK;
    // 본문 status는 ApiResponseStatusAdvice가 실제 상태 코드로 맞춘다
    return ResponseEntity.status(status).body(ApiResponse.success(response));
  }

  @Operation(
      summary = "밴드 프로필 문의하기",
      description =
          "밴드 프로필에서 공고 없이 문의한다. 문의하는 밴드와 프로필 밴드의 채팅방을 만들고, "
              + "이미 같은 밴드 프로필에 문의했으면 기존 방을 돌려준다.\n\n"
              + "- 새로 만들면 201, 기존 방이면 200 (data.created로도 구분)\n"
              + "- bandId는 내가 대표자인 밴드여야 한다\n"
              + "- 수락·거절이 없다 (방 상세의 canAnswer는 항상 false, recruitPostId·inquiryStatus는 null)\n"
              + "- 방향마다 따로다: A가 B에게, B가 A에게 문의하면 서로 다른 방이다\n\n"
              + "에러: AUTH_005(대표자가 아닌 밴드), BAND_004(없거나 삭제된 밴드), CHAT_002(우리 밴드), "
              + "CHAT_006(동시에 같은 문의, 다시 요청하면 기존 방)")
  @PostMapping("/band-inquiries")
  public ResponseEntity<ApiResponse<InquiryCreateResponse>> createBandInquiry(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid BandInquiryCreateRequest request) {
    InquiryCreateResponse response = chatRoomService.createBandInquiry(userId, request);
    HttpStatus status = response.created() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(status).body(ApiResponse.success(response));
  }

  @Operation(
      summary = "채팅방 상세",
      description =
          "상대 밴드·공연 정보, 수락 상태, 입력창(canWrite)·수락 버튼(canAnswer) 노출 여부, "
              + "내가 마지막으로 읽은 메시지(myLastReadMessageId).\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(두 밴드의 멤버가 아님)")
  @GetMapping("/{roomId}")
  public ApiResponse<ChatRoomDetailResponse> getDetail(
      @PathVariable Long roomId, @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(chatRoomService.getDetail(roomId, userId));
  }

  @Operation(
      summary = "공연 채팅방",
      description =
          "합동공연 페이지의 공연 채팅 바로가기. 공연마다 하나인 참여 팀 대표자 채팅방을 돌려준다(방 상세와 같은 형식).\n\n"
              + "- 참여 팀(주최 포함)의 멤버는 볼 수 있고, 대표자만 메시지를 보낼 수 있다\n"
              + "- 첫 팀이 합류(문의 수락)할 때 방이 생긴다. 그 전에는 CHAT_001\n"
              + "- 공연에서 빠진 팀은 바로 방에서도 빠진다\n"
              + "- 메시지 보내기·조회·읽음·실시간 수신은 방 id로 기존 API를 그대로 쓴다\n\n"
              + "에러: CHAT_001(방이 아직 없음), AUTH_005(참여 팀 멤버가 아님)")
  @GetMapping("/concerts/{concertId}")
  public ApiResponse<ChatRoomDetailResponse> getConcertRoom(
      @PathVariable Long concertId, @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(chatRoomService.getConcertRoom(concertId, userId));
  }

  @Operation(
      summary = "메시지 보내기",
      description =
          "두 밴드의 대표자만 보낼 수 있다. 양쪽 밴드의 대표자면 bandId로 보낼 밴드를 고른다.\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(대표자가 아님), MODERATION_001(금지어 포함), "
              + "- 내가 대표자인 팀이 모두 보낸 팀(senderBands)으로 표시된다. 두 팀 모두의 대표자면 두 팀 (#30)\n"
              + "입력값 오류(빈 메시지, 1000자 초과)")
  @PostMapping("/{roomId}/messages")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<ChatMessageResponse> send(
      @PathVariable Long roomId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid ChatMessageSendRequest request) {
    return ApiResponse.success(chatMessageService.send(roomId, userId, request));
  }

  @Operation(
      summary = "메시지 목록",
      description =
          "최신순으로 돌려준다. 이전 메시지는 nextCursor를 before로 보내 더 불러온다. "
              + "조회만 하고 읽음 처리는 하지 않는다(읽음 처리 API를 따로 부른다).\n\n"
              + "- size 기본 30, 최대 100(넘으면 100)\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(두 밴드의 멤버가 아님)")
  @GetMapping("/{roomId}/messages")
  public ApiResponse<ChatMessageListResponse> listMessages(
      @PathVariable Long roomId,
      @Parameter(description = "이 id보다 이전 메시지. 없으면 최신부터") @RequestParam(required = false)
          Long before,
      @Parameter(description = "가져올 개수(기본 30, 최대 100)") @RequestParam(defaultValue = "30") int size,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(chatMessageService.list(roomId, userId, before, pageSize(size)));
  }

  @Operation(
      summary = "읽음 처리",
      description =
          "화면에 보여 준 마지막 메시지까지 읽음으로 처리한다. 읽음 위치는 앞으로만 움직이고, "
              + "더 이전 메시지를 보내면 아무것도 바뀌지 않는다.\n\n"
              + "채팅방에 들어갈 때, 새 메시지를 화면에 보여 줄 때 부른다(자주 부르지 않게 몇 초 단위로 묶기 권장).\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(두 밴드의 멤버가 아님), CHAT_007(이 방의 메시지가 아님)")
  @PatchMapping("/{roomId}/read")
  public ApiResponse<Map<String, Object>> markRead(
      @PathVariable Long roomId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid ChatReadRequest request) {
    chatReadService.markRead(roomId, userId, request.lastReadMessageId());
    return ApiResponse.success();
  }

  @Operation(
      summary = "채팅방 나가기",
      description =
          "내 메시지함에서 숨긴다. 대화와 권한은 그대로라 알림·링크로 들어오면 방을 열 수 있다.\n\n"
              + "- 나간 뒤 새 메시지(시스템 메시지 포함)가 생기면 메시지함에 다시 보인다\n"
              + "- 같은 공고·밴드 프로필에 다시 문의하면 다시 보인다\n"
              + "- 나가기는 사람마다 따로다(같은 밴드의 다른 멤버에게는 그대로 보인다)\n"
              + "- 공연 채팅방은 공연일이 끝난(23:59가 지난) 뒤에만 나갈 수 있다. 방 상세·메시지함의 canLeave로 버튼을 숨긴다\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(방의 멤버가 아님), CHAT_009(공연이 끝나지 않은 공연 채팅방)")
  @PostMapping("/{roomId}/leave")
  public ApiResponse<Map<String, Object>> leave(
      @PathVariable Long roomId, @AuthenticationPrincipal Long userId) {
    chatRoomUserStateService.leave(roomId, userId);
    return ApiResponse.success();
  }

  @Operation(
      summary = "문의 수락",
      description =
          "문의한 밴드를 공연의 참여 팀으로 추가하고, 채팅방에 수락 시스템 메시지(ACCEPTED)를 남긴다. "
              + "응답은 그 시스템 메시지다. 클라이언트는 합동공연 페이지 바로가기를 함께 보여 준다.\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(공고 밴드의 대표자가 아님), CHAT_012(차단한 상대), CHAT_013(차단당함), "
              + "CHAT_003(이미 수락·거절함), CONCERT_001(공연이 삭제됨), CONCERT_017(끝난 공연은 수락할 수 없음)")
  @PostMapping("/{roomId}/accept")
  public ApiResponse<ChatMessageResponse> accept(
      @PathVariable Long roomId, @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(chatInquiryAnswerService.accept(roomId, userId));
  }

  @Operation(
      summary = "문의 거절",
      description =
          "채팅방에 거절 시스템 메시지(REJECTED)를 남긴다. 응답은 그 시스템 메시지다.\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(공고 밴드의 대표자가 아님), CHAT_003(이미 수락·거절함)")
  @PostMapping("/{roomId}/reject")
  public ApiResponse<ChatMessageResponse> reject(
      @PathVariable Long roomId, @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(chatInquiryAnswerService.reject(roomId, userId));
  }

  @Operation(
      summary = "메시지함 (채팅방 목록)",
      description =
          "내 밴드가 참여한 채팅방을 최근 활동순(마지막 메시지, 없으면 방을 만든 시각)으로 돌려준다.\n\n"
              + "- tab: ALL 전체(기본), RECEIVED 받은 문의, SENT 보낸 문의, CONCERT 공연 채팅\n"
              + "- direction: RECEIVED 받은 문의, SENT 보낸 문의 (공연 채팅방은 null)\n"
              + "- counterpartBand: 상대 밴드 (공연 채팅방은 null, concertTitle로 표시)\n"
              + "- unreadCount: 안 읽은 메시지 수 (내가 보낸 메시지 제외, 시스템 메시지 포함)\n"
              + "- page는 1부터(1보다 작으면 1)·최대 10000, size 기본 20·최대 100(넘으면 100)\n\n"
              + "에러: COMMON_004(목록에 없는 tab, 10000 넘는 page)\n\n"
              + "**알림 끄기는 아직 없다**")
  @GetMapping
  public ApiResponse<PageResponse<ChatRoomSummaryResponse>> listRooms(
      @Parameter(description = "탭 (ALL, RECEIVED, SENT, CONCERT)")
          @RequestParam(defaultValue = "ALL")
          ChatRoomTab tab,
      @Parameter(description = "페이지(1부터, 최대 10000)")
          @RequestParam(defaultValue = "1")
          @Max(value = 10000, message = "페이지는 10000 이하여야 합니다.")
          int page,
      @Parameter(description = "페이지 크기(기본 20, 최대 100)") @RequestParam(defaultValue = "20") int size,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(
        chatRoomService.list(userId, tab, Math.max(page, 1), roomPageSize(size)));
  }

  @Operation(
      summary = "채팅방 알림 끄기·켜기",
      description =
          "이 방의 새 메시지 알림을 끄거나 켠다. 사람마다 따로 저장되고, 방을 볼 수 있으면 팀원도 할 수 있다.\n\n"
              + "- 끈 방도 메시지함에 그대로 보이고 안 읽은 수도 센다 (앱은 이름 옆 알림 꺼짐 표시, 안 읽은 수 회색)\n"
              + "- 방 상세·메시지함의 muted로 지금 상태를 알 수 있다\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(방의 멤버가 아님), COMMON_004(muted 누락)")
  @PatchMapping("/{roomId}/notification")
  public ApiResponse<Map<String, Object>> changeNotification(
      @PathVariable Long roomId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid ChatNotificationRequest request) {
    chatRoomUserStateService.changeMuted(roomId, userId, request.muted());
    return ApiResponse.success();
  }

  @Operation(
      summary = "채팅방 신고",
      description =
          "채팅방을 신고한다 (#60). 문의방·공연 채팅방 모두 가능하고, 같은 방도 여러 번 신고할 수 있다.\n\n"
              + "- reason은 하나만 고른다. ETC(기타)면 detail이 필수(100자 이하)\n"
              + "- 신고 시점의 최근 메시지 20개가 운영자에게 함께 전달된다. 신고한 사람은 상대에게 알리지 않는다\n"
              + "- 앱은 \"신고가 접수됐어요.\" 토스트\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(방의 멤버가 아님), REPORT_001(기타 내용 없음), "
              + "COMMON_004(사유 누락·내용 100자 초과)")
  @PostMapping("/{roomId}/reports")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<ReportCreateResponse> report(
      @PathVariable Long roomId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid ReportCreateRequest request) {
    return ApiResponse.success(chatRoomReportService.report(roomId, userId, request));
  }

  @Operation(
      summary = "문의 채팅방 차단",
      description =
          "상대 밴드의 지금 대표자를 차단한다 (#60). 계정 단위라 대표자를 위임해도 넘어가지 않는다.\n\n"
              + "- 이 방은 내 메시지함에서 사라지고, 상대가 메시지를 보내도 다시 나타나지 않으며 푸시도 오지 않는다\n"
              + "- 상대에게는 알리지 않고 상대 쪽 방은 그대로다\n"
              + "- 차단한 사이에는 서로 새 문의를 보낼 수 없다 (CHAT_012, CHAT_013)\n"
              + "- 팝업 문구는 방 상세의 blockTarget을 쓴다. blockTarget이 null이면 차단하기를 숨긴다\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(방의 멤버가 아님), CHAT_010(공연 채팅방), "
              + "CHAT_011(차단할 수 없는 상대)")
  @PostMapping("/{roomId}/block")
  public ApiResponse<Map<String, Object>> block(
      @PathVariable Long roomId, @AuthenticationPrincipal Long userId) {
    chatBlockService.block(roomId, userId);
    return ApiResponse.success();
  }

  private static int roomPageSize(int size) {
    if (size < 1) {
      return DEFAULT_ROOM_PAGE_SIZE;
    }
    return Math.min(size, MAX_ROOM_PAGE_SIZE);
  }

  private static int pageSize(int size) {
    if (size < 1) {
      return DEFAULT_MESSAGE_PAGE_SIZE;
    }
    return Math.min(size, MAX_MESSAGE_PAGE_SIZE);
  }
}
