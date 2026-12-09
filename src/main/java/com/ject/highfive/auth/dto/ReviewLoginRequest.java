package com.ject.highfive.auth.dto;

import com.ject.highfive.auth.entity.ReviewAccount;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReviewLoginRequest(
    @Schema(description = "심사용 계정 아이디", example = "review-ios")
        @NotBlank(message = "아이디는 필수입니다.")
        @Size(max = ReviewAccount.LOGIN_ID_MAX_LENGTH, message = "아이디가 너무 깁니다.")
        String loginId,
    @Schema(description = "심사용 계정 비밀번호")
        @NotBlank(message = "비밀번호는 필수입니다.")
        @Size(max = ReviewAccount.PASSWORD_MAX_LENGTH, message = "비밀번호가 너무 깁니다.")
        String password) {}
