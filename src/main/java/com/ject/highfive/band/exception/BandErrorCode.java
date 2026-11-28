package com.ject.highfive.band.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum BandErrorCode implements ErrorCode {
  // 저장하는 순간 살아 있는 다른 밴드가 같은 이름을 쓰고 있음 (중복 확인 이후 먼저 가져간 경우 포함)
  NAME_DUPLICATED(HttpStatus.CONFLICT, "BAND_001", "이미 사용 중인 밴드 이름입니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
