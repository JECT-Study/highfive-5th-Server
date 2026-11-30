package com.ject.highfive.band.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

public record BandJoinRequest(
    @Schema(description = "방 코드 (영문+숫자 4자리). 소문자로 보내도 대문자로 바꿔 비교한다", example = "K7QX")
        @NotBlank(message = "방 코드는 필수입니다.")
        // 복사해 붙인 앞뒤 공백·탭·줄바꿈은 허용한다 (\\s = 정규식 공백 문자). 지나치게 긴 입력은 막는다
        @Size(max = 20, message = "방 코드는 영문·숫자 4자리여야 합니다.")
        @Pattern(regexp = "^\\s*[A-Za-z0-9]{4}\\s*$", message = "방 코드는 영문·숫자 4자리여야 합니다.")
        String inviteCode) {

  // 검증을 통과한 뒤에만 부른다. 발급하는 코드는 대문자라 앞뒤 공백을 빼고 대문자로 맞춘다
  public String normalizedInviteCode() {
    return inviteCode.trim().toUpperCase(Locale.ROOT);
  }
}
