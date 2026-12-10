package com.ject.highfive.report.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ReportErrorCode implements ErrorCode {
  DETAIL_REQUIRED(HttpStatus.BAD_REQUEST, "REPORT_001", "기타 사유를 입력해 주세요.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
