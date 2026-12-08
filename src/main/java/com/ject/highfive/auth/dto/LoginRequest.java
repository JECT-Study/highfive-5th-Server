package com.ject.highfive.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
    @Schema(description = "소셜 SDK에서 받은 OIDC ID 토큰 (카카오 idToken / 구글 idToken / 애플 identityToken)")
        @NotBlank(message = "토큰은 필수입니다.")
        String token,
    @Schema(description = "애플 로그인 인가 코드 (선택, 탈퇴 시 애플 토큰 폐기용 refresh token 교환에 사용)", nullable = true)
        @Size(max = 1000, message = "인가 코드가 너무 깁니다.")
        String authorizationCode) {

  public LoginRequest(String token) {
    this(token, null);
  }
}
