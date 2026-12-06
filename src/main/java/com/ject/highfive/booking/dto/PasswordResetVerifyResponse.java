package com.ject.highfive.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record PasswordResetVerifyResponse(
    @Schema(description = "새 비밀번호 설정에 보내는 값. 10분 안에 한 번만 쓸 수 있다") String resetToken) {}
