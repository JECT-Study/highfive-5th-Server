package com.ject.highfive.chat.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ChatReadRequest(
    @Schema(description = "화면에 보여 준 마지막 메시지 ID. 이 메시지까지 읽음으로 처리한다", example = "120")
        @NotNull(message = "마지막으로 읽은 메시지 ID는 필수입니다.")
        Long lastReadMessageId) {}
