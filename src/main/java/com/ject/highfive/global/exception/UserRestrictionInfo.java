package com.ject.highfive.global.exception;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

// 이용 제한 계정 응답(403 AUTH_010)의 data 본문.
// 영구 제한이면 restrictedUntil은 생략하지 않고 null로 내려간다
public record UserRestrictionInfo(
    @Schema(description = "이용 제한 사유", example = "욕설, 괴롭힘") String reason,
    @Schema(description = "이용 제한 종료 시각 (영구 제한이면 null)", nullable = true)
        LocalDateTime restrictedUntil,
    @Schema(description = "이의 제기 문의 이메일", example = "highfive.jjak@gmail.com")
        String contactEmail) {

  public static final String DEFAULT_REASON = "운영 정책 위반";
  public static final String CONTACT_EMAIL = "highfive.jjak@gmail.com";

  public static UserRestrictionInfo of(String reason, LocalDateTime restrictedUntil) {
    String resolvedReason = reason == null || reason.isBlank() ? DEFAULT_REASON : reason;
    return new UserRestrictionInfo(resolvedReason, restrictedUntil, CONTACT_EMAIL);
  }
}
