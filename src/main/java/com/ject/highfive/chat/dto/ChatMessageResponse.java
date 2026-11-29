package com.ject.highfive.chat.dto;

import com.ject.highfive.chat.entity.ChatMessage;
import com.ject.highfive.chat.entity.ChatMessageType;
import com.ject.highfive.chat.entity.SystemMessageType;
import com.ject.highfive.user.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

// 메시지 목록의 한 항목. WebSocket으로 보내는 메시지(PR 5)도 같은 형식을 쓴다
public record ChatMessageResponse(
    Long messageId,
    Long chatRoomId,
    ChatMessageType type,
    @Schema(description = "시스템 메시지 종류. 문구는 클라이언트가 만든다") SystemMessageType systemType,
    Long senderUserId,
    Long senderBandId,
    String senderNickname,
    String senderProfileImageUrl,
    String content,
    LocalDateTime createdAt) {

  // sender는 시스템 메시지거나 회원을 못 찾으면 null
  public static ChatMessageResponse of(ChatMessage message, User sender) {
    return new ChatMessageResponse(
        message.getId(),
        message.getRoom().getId(),
        message.getType(),
        message.getSystemType(),
        message.getSenderUserId(),
        message.getSenderBandId(),
        sender == null ? null : sender.getNickname(),
        sender == null ? null : sender.getProfileImageUrl(),
        message.getContent(),
        message.getCreatedAt());
  }
}
