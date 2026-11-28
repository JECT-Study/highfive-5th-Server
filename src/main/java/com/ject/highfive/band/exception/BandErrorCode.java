package com.ject.highfive.band.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum BandErrorCode implements ErrorCode {
  // 저장하는 순간 살아 있는 다른 밴드가 같은 이름을 쓰고 있음 (중복 확인 이후 먼저 가져간 경우 포함)
  NAME_DUPLICATED(HttpStatus.CONFLICT, "BAND_001", "이미 사용 중인 밴드 이름입니다."),
  // 방 코드로 찾을 수 있는 살아 있는 밴드가 없음 (없는 코드, 삭제된 밴드의 코드)
  INVITE_CODE_NOT_FOUND(HttpStatus.NOT_FOUND, "BAND_002", "잘못된 방 코드입니다."),
  // 이미 이 밴드에 소속(ACTIVE)돼 있음 (합류 버튼을 두 번 눌러 동시에 들어온 경우 포함)
  ALREADY_JOINED(HttpStatus.CONFLICT, "BAND_003", "이미 합류한 밴드입니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
