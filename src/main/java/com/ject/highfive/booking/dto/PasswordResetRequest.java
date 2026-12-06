package com.ject.highfive.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

// 비밀번호 분실 3단계: 새 비밀번호 설정 (#39)
public record PasswordResetRequest(
    @Schema(description = "인증번호 확인에서 받은 값") @NotBlank(message = "본인 인증을 먼저 해 주세요.")
        String resetToken,
    @Schema(description = "새 비밀번호 숫자 4자리", example = "5678")
        @NotNull(message = "비밀번호는 필수입니다.")
        @Pattern(regexp = "^[0-9]{4}$", message = "비밀번호는 숫자 4자리여야 합니다.")
        String password,
    @Schema(description = "새 비밀번호 확인", example = "5678") @NotNull(message = "비밀번호를 한 번 더 입력해 주세요.")
        String passwordConfirm) {

  public boolean passwordConfirmed() {
    return password.equals(passwordConfirm);
  }
}
