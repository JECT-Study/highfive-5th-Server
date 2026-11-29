package com.ject.highfive.chat.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ChatMessageListResponse(
    @Schema(description = "최신순 메시지. 화면에는 뒤집어서 그린다") List<ChatMessageResponse> messages,
    boolean hasNext,
    @Schema(description = "이전 메시지를 더 불러올 때 before로 보낼 값. 없으면 null") Long nextCursor) {}
