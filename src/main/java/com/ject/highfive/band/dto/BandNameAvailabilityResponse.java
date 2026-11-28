package com.ject.highfive.band.dto;

import io.swagger.v3.oas.annotations.media.Schema;

// 형식·중복 오류도 에러가 아니라 available: false + 사유로 돌려준다 (닉네임 확인과 같은 방식)
public record BandNameAvailabilityResponse(
    boolean available,
    @Schema(
            description = "사용할 수 없는 이유. 사용 가능하면 null",
            nullable = true,
            allowableValues = {INVALID_LENGTH, INVALID_CHARACTER, DUPLICATED})
        String reason) {

  public static final String INVALID_LENGTH = "INVALID_LENGTH";
  public static final String INVALID_CHARACTER = "INVALID_CHARACTER";
  public static final String DUPLICATED = "DUPLICATED";

  public static BandNameAvailabilityResponse usable() {
    return new BandNameAvailabilityResponse(true, null);
  }

  public static BandNameAvailabilityResponse unavailable(String reason) {
    return new BandNameAvailabilityResponse(false, reason);
  }
}
