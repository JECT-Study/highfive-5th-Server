package com.ject.highfive.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// 비밀번호 분실 1단계: 인증번호 받기 (#39)
public record PasswordResetCodeRequest(
    @Schema(description = "휴대폰 번호. 하이픈은 있어도 없어도 된다", example = "010-1234-5678")
        @NotBlank(message = "휴대폰 번호를 입력해 주세요.")
        @Pattern(regexp = "^01[0-9]-?[0-9]{3,4}-?[0-9]{4}$", message = "휴대폰 번호 형식이 올바르지 않습니다.")
        String phone) {

  public String normalizedPhone() {
    return phone.replace("-", "");
  }
}
