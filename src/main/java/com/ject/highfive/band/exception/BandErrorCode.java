package com.ject.highfive.band.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum BandErrorCode implements ErrorCode {
  // BAND_001(이름 중복)은 이름 중복을 허용하면서 쓰지 않는다 (결정 #90). 번호는 다시 쓰지 않는다
  // 방 코드로 찾을 수 있는 살아 있는 밴드가 없음 (없는 코드, 삭제된 밴드의 코드)
  INVITE_CODE_NOT_FOUND(HttpStatus.NOT_FOUND, "BAND_002", "잘못된 방 코드입니다."),
  // 이미 이 밴드에 소속(ACTIVE)돼 있음 (합류 버튼을 두 번 눌러 동시에 들어온 경우 포함)
  ALREADY_JOINED(HttpStatus.CONFLICT, "BAND_003", "이미 합류한 밴드입니다."),
  // 밴드 id로 찾을 수 있는 살아 있는 밴드가 없음 (없는 id, 삭제된 밴드)
  BAND_NOT_FOUND(HttpStatus.NOT_FOUND, "BAND_004", "존재하지 않는 밴드입니다."),
  // 위임·내보내기 대상이 이 밴드에 지금 소속된 팀원이 아님 (없는 회원, 다른 밴드 회원, 이미 나간 회원)
  MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "BAND_005", "이 밴드의 팀원이 아닙니다."),
  // 대표자가 자기 자신을 위임·내보내기 대상으로 고름
  CANNOT_TARGET_SELF(HttpStatus.BAD_REQUEST, "BAND_006", "자기 자신은 선택할 수 없습니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
