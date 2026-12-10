package com.ject.highfive.chat.dto;

import com.ject.highfive.chat.entity.ChatMessage;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatMessageSendRequest(
    @Schema(description = "메시지 내용 (1~1000자)", example = "안녕하세요! 공연 문의드립니다.")
        @NotBlank(message = "메시지를 입력해 주세요.")
        @Size(max = ChatMessage.CONTENT_MAX_LENGTH, message = "메시지는 1000자 이하여야 합니다.")
        String content,
    @Schema(description = "더 이상 쓰지 않는다. 보내도 무시하고, 내가 대표자인 팀이 모두 표시된다", deprecated = true)
        Long bandId) {}
