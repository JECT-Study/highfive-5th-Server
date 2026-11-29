package com.ject.highfive.chat.dto;

import com.ject.highfive.chat.entity.ChatRoom;
import io.swagger.v3.oas.annotations.media.Schema;

public record InquiryCreateResponse(
    Long chatRoomId,
    @Schema(description = "새로 만든 방이면 true, 이미 문의한 공고라 기존 방이면 false") boolean created) {

  public static InquiryCreateResponse created(ChatRoom room) {
    return new InquiryCreateResponse(room.getId(), true);
  }

  public static InquiryCreateResponse existing(ChatRoom room) {
    return new InquiryCreateResponse(room.getId(), false);
  }
}
