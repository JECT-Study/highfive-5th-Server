package com.ject.highfive.entry.dto;

import io.swagger.v3.oas.annotations.media.Schema;

// 입장 현황 (#47). 모두 매수(사람 수) 기준
public record EntryStatusResponse(
    @Schema(description = "입금 확인 인원 (입금 완료·입장 매수). 현장 신청은 입장하면 들어간다") int confirmedCount,
    @Schema(description = "입장 인원 (입장 처리된 QR 수)") int enteredCount,
    @Schema(description = "판매 수량 한도") int salesLimit,
    @Schema(description = "입장 인원이 판매 한도를 넘었는지. true면 경고를 보여 준다") boolean overLimit) {

  public static EntryStatusResponse of(int confirmedCount, int enteredCount, int salesLimit) {
    return new EntryStatusResponse(
        confirmedCount, enteredCount, salesLimit, enteredCount > salesLimit);
  }
}
