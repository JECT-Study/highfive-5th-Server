package com.ject.highfive.band.dto;

import com.ject.highfive.band.entity.Band;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BandJoinRequest(
    @Schema(description = "방 코드 (영문+숫자 4자리). 소문자로 보내도 대문자로 바꿔 비교한다", example = "K7QX")
        @NotBlank(message = "방 코드는 필수입니다.")
        @Size(max = Band.INVITE_CODE_INPUT_MAX_LENGTH, message = Band.INVITE_CODE_FORMAT_MESSAGE)
        @Pattern(regexp = Band.INVITE_CODE_PATTERN, message = Band.INVITE_CODE_FORMAT_MESSAGE)
        String inviteCode) {

  // 검증을 통과한 뒤에만 부른다. 발급하는 코드는 대문자라 앞뒤 공백을 빼고 대문자로 맞춘다
  public String normalizedInviteCode() {
    return Band.normalizeInviteCode(inviteCode);
  }
}
