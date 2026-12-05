package com.ject.highfive.entry.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum EntryErrorCode implements ErrorCode {
  INVALID_QR(HttpStatus.NOT_FOUND, "ENTRY_001", "확인할 수 없는 QR이에요."),
  OTHER_CONCERT_QR(HttpStatus.BAD_REQUEST, "ENTRY_002", "다른 공연의 QR이에요."),
  NOT_ENTERABLE(HttpStatus.CONFLICT, "ENTRY_003", "입금 대기이거나 취소된 신청이라 입장할 수 없어요."),
  ALREADY_ENTERED(HttpStatus.CONFLICT, "ENTRY_004", "이미 입장한 QR이에요."),
  ALL_ENTERED(HttpStatus.CONFLICT, "ENTRY_005", "모두 입장했어요.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
