package com.ject.highfive.chat.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ChatNotificationRequest(
    @Schema(description = "true면 이 방의 새 메시지 알림을 끈다, false면 켠다", example = "true")
        @NotNull(message = "알림 끄기 여부는 필수입니다.")
        Boolean muted) {}
