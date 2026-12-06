package com.ject.highfive.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// 비밀번호 분실 2단계: 인증번호 확인 (#39)
public record PasswordResetVerifyRequest(
    @Schema(description = "인증번호를 받은 휴대폰 번호", example = "010-1234-5678")
        @NotBlank(message = "휴대폰 번호를 입력해 주세요.")
        @Pattern(regexp = "^01[0-9]-?[0-9]{3,4}-?[0-9]{4}$", message = "휴대폰 번호 형식이 올바르지 않습니다.")
        String phone,
    @Schema(description = "인증번호 6자리", example = "123456")
        @NotBlank(message = "인증번호를 입력해 주세요.")
        @Pattern(regexp = "^[0-9]{6}$", message = "인증번호는 숫자 6자리예요.")
        String code) {

  public String normalizedPhone() {
    return phone.replace("-", "");
  }
}
