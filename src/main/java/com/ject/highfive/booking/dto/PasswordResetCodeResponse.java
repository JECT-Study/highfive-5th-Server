package com.ject.highfive.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record PasswordResetCodeResponse(
    @Schema(description = "인증번호 만료 시각. 3분 타이머에 쓴다") LocalDateTime expiresAt) {}
