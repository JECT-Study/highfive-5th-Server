package com.ject.highfive.chat.controller;

import com.ject.highfive.chat.dto.ChatMessageListResponse;
import com.ject.highfive.chat.dto.ChatMessageResponse;
import com.ject.highfive.chat.dto.ChatMessageSendRequest;
import com.ject.highfive.chat.dto.ChatRoomDetailResponse;
import com.ject.highfive.chat.dto.InquiryCreateRequest;
import com.ject.highfive.chat.dto.InquiryCreateResponse;
import com.ject.highfive.chat.service.ChatMessageService;
import com.ject.highfive.chat.service.ChatRoomService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "채팅", description = "문의 채팅방 만들기·상세, 메시지 보내기·조회")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/chat-rooms")
public class ChatRoomController {

  private static final int DEFAULT_MESSAGE_PAGE_SIZE = 30;
  private static final int MAX_MESSAGE_PAGE_SIZE = 100;

  private final ChatRoomService chatRoomService;
  private final ChatMessageService chatMessageService;

  @Operation(
      summary = "공고 문의하기",
      description =
          "공고를 올린 밴드와 문의하는 밴드의 채팅방을 만든다. 이미 문의한 공고면 기존 방을 돌려준다.\n\n"
              + "- 새로 만들면 201, 기존 방이면 200 (data.created로도 구분)\n"
              + "- bandId는 내가 대표자인 밴드여야 한다\n\n"
              + "에러: AUTH_005(대표자가 아닌 밴드), RECRUIT_001(없는 공고), CHAT_002(우리 밴드 공고), "
              + "CHAT_004(마감된 공고), CHAT_006(동시에 같은 문의, 다시 요청하면 기존 방)\n\n"
              + "**밴드는 임시 목록(bandId 1~5, 사용자 1~5가 각 밴드의 대표자)을 쓴다**")
  @PostMapping("/inquiries")
  public ResponseEntity<ApiResponse<InquiryCreateResponse>> createInquiry(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid InquiryCreateRequest request) {
    InquiryCreateResponse response = chatRoomService.createInquiry(userId, request);
    HttpStatus status = response.created() ? HttpStatus.CREATED : HttpStatus.OK;
    // 본문 status는 ApiResponseStatusAdvice가 실제 상태 코드로 맞춘다
    return ResponseEntity.status(status).body(ApiResponse.success(response));
  }

  @Operation(
      summary = "채팅방 상세",
      description =
          "상대 밴드·공연 정보, 수락 상태, 입력창(canWrite)·수락 버튼(canAnswer) 노출 여부.\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(두 밴드의 멤버가 아님)")
  @GetMapping("/{roomId}")
  public ApiResponse<ChatRoomDetailResponse> getDetail(
      @PathVariable Long roomId, @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(chatRoomService.getDetail(roomId, userId));
  }

  @Operation(
      summary = "메시지 보내기",
      description =
          "두 밴드의 대표자만 보낼 수 있다. 양쪽 밴드의 대표자면 bandId로 보낼 밴드를 고른다.\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(대표자가 아님), CHAT_005(bandId 필요), "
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
          "최신순으로 돌려준다. 이전 메시지는 nextCursor를 before로 보내 더 불러온다.\n\n"
              + "- size 기본 30, 최대 100(넘으면 100)\n\n"
              + "에러: CHAT_001(없는 방), AUTH_005(두 밴드의 멤버가 아님)")
  @GetMapping("/{roomId}/messages")
  public ApiResponse<ChatMessageListResponse> list(
      @PathVariable Long roomId,
      @Parameter(description = "이 id보다 이전 메시지. 없으면 최신부터") @RequestParam(required = false)
          Long before,
      @Parameter(description = "가져올 개수(기본 30, 최대 100)") @RequestParam(defaultValue = "30") int size,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(chatMessageService.list(roomId, userId, before, pageSize(size)));
  }

  private static int pageSize(int size) {
    if (size < 1) {
      return DEFAULT_MESSAGE_PAGE_SIZE;
    }
    return Math.min(size, MAX_MESSAGE_PAGE_SIZE);
  }
}
