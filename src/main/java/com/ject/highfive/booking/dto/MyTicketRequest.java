package com.ject.highfive.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// 내 티켓 조회·취소 (#38, #42). 로그인이 없어 요청마다 번호와 비밀번호를 보낸다
public record MyTicketRequest(
    @Schema(description = "휴대폰 번호. 하이픈은 있어도 없어도 된다", example = "010-1234-5678")
        @NotBlank(message = "휴대폰 번호를 입력해 주세요.")
        @Pattern(regexp = "^01[0-9]-?[0-9]{3,4}-?[0-9]{4}$", message = "휴대폰 번호 형식이 올바르지 않습니다.")
        String phone,
    @Schema(description = "숫자 4자리 비밀번호", example = "1234") @NotBlank(message = "비밀번호를 입력해 주세요.")
        String password) {

  // 신청할 때처럼 숫자만 남겨 저장된 번호와 비교한다
  public String normalizedPhone() {
    return phone.replace("-", "");
  }
}
