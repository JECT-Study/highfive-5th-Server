package com.ject.highfive.chat.dto;

import com.ject.highfive.chat.entity.ChatMessage;
import com.ject.highfive.chat.entity.ChatMessageType;
import com.ject.highfive.chat.entity.SystemMessageType;
import com.ject.highfive.user.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

// 메시지 목록의 한 항목. WebSocket으로 보내는 메시지도 같은 형식을 쓴다
public record ChatMessageResponse(
    Long messageId,
    Long chatRoomId,
    ChatMessageType type,
    @Schema(description = "시스템 메시지 종류(ACCEPTED, REJECTED, LEADER_CHANGED). 문구는 클라이언트가 만든다")
        SystemMessageType systemType,
    Long senderUserId,
    Long senderBandId,
    String senderNickname,
    String senderProfileImageUrl,
    @Schema(description = "시스템 메시지의 대상 회원. LEADER_CHANGED면 새 대표자") Long subjectUserId,
    @Schema(description = "시스템 메시지의 대상 밴드. LEADER_CHANGED면 대표자가 바뀐 밴드") Long subjectBandId,
    @Schema(description = "대상 회원의 지금 닉네임. LEADER_CHANGED면 \"대표자가 {subjectNickname}님으로 변경되었습니다\"")
        String subjectNickname,
    String content,
    LocalDateTime createdAt) {

  // 대상이 없는 메시지 (일반 메시지, 수락·거절)
  public static ChatMessageResponse of(ChatMessage message, User sender) {
    return of(message, sender, null);
  }

  // sender·subject는 없거나 회원을 못 찾으면 null
  public static ChatMessageResponse of(ChatMessage message, User sender, User subject) {
    return new ChatMessageResponse(
        message.getId(),
        message.getRoom().getId(),
        message.getType(),
        message.getSystemType(),
        message.getSenderUserId(),
        message.getSenderBandId(),
        sender == null ? null : sender.getNickname(),
        sender == null ? null : sender.getProfileImageUrl(),
        message.getSubjectUserId(),
        message.getSubjectBandId(),
        subject == null ? null : subject.getNickname(),
        message.getContent(),
        message.getCreatedAt());
  }
}
