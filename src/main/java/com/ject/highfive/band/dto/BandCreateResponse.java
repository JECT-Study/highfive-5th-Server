package com.ject.highfive.band.dto;

import com.ject.highfive.band.entity.Band;
import io.swagger.v3.oas.annotations.media.Schema;

public record BandCreateResponse(
    Long bandId,
    String name,
    @Schema(description = "방 코드 (영문 대문자+숫자 4자리). 복사·공유해 팀원을 초대한다", example = "K7QX")
        String inviteCode) {

  public static BandCreateResponse from(Band band) {
    return new BandCreateResponse(band.getId(), band.getName(), band.getInviteCode());
  }
}
