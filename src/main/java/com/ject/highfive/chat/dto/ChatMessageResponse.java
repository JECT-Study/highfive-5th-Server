package com.ject.highfive.chat.dto;

import com.ject.highfive.chat.entity.ChatMessage;
import com.ject.highfive.chat.entity.ChatMessageType;
import com.ject.highfive.chat.entity.SystemMessageType;
import com.ject.highfive.user.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

// 메시지 목록의 한 항목. WebSocket으로 보내는 메시지도 같은 형식을 쓴다
public record ChatMessageResponse(
    Long messageId,
    Long chatRoomId,
    ChatMessageType type,
    @Schema(description = "시스템 메시지 종류(ACCEPTED, REJECTED, LEADER_CHANGED). 문구는 클라이언트가 만든다")
        SystemMessageType systemType,
    Long senderUserId,
    @Schema(description = "보낸 팀 하나(가장 작은 id). 이전 클라이언트 호환용이라 senderBands를 쓴다") Long senderBandId,
    @Schema(description = "보낸 대표자의 팀. 두 팀 모두의 대표자면 두 팀. 시스템 메시지는 빈 목록")
        List<ChatRoomDetailResponse.BandResponse> senderBands,
    String senderNickname,
    String senderProfileImageUrl,
    @Schema(description = "시스템 메시지의 대상 회원. LEADER_CHANGED면 새 대표자") Long subjectUserId,
    @Schema(description = "시스템 메시지의 대상 밴드. LEADER_CHANGED면 대표자가 바뀐 밴드") Long subjectBandId,
    @Schema(description = "대상 회원의 지금 닉네임. LEADER_CHANGED면 \"대표자가 {subjectNickname}님으로 변경되었습니다\"")
        String subjectNickname,
    String content,
    LocalDateTime createdAt) {

  // 시스템 메시지 (수락·거절). 보낸 사람·팀이 없다
  public static ChatMessageResponse of(ChatMessage message, User sender) {
    return of(message, sender, null, List.of());
  }

  // 대표자 변경처럼 대상 회원이 있는 시스템 메시지
  public static ChatMessageResponse of(ChatMessage message, User sender, User subject) {
    return of(message, sender, subject, List.of());
  }

  // sender·subject는 없거나 회원을 못 찾으면 null
  public static ChatMessageResponse of(
      ChatMessage message,
      User sender,
      User subject,
      List<ChatRoomDetailResponse.BandResponse> senderBands) {
    return new ChatMessageResponse(
        message.getId(),
        message.getRoom().getId(),
        message.getType(),
        message.getSystemType(),
        message.getSenderUserId(),
        message.getSenderBandId(),
        senderBands,
        sender == null ? null : sender.getNickname(),
        sender == null ? null : sender.getProfileImageUrl(),
        message.getSubjectUserId(),
        message.getSubjectBandId(),
        subject == null ? null : subject.getNickname(),
        message.getContent(),
        message.getCreatedAt());
  }
}
