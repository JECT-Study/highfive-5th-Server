package com.ject.highfive.user.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements ErrorCode {
  // 저장하는 순간 다른 회원이 같은 닉네임을 쓰고 있음 (중복 확인 이후 먼저 가져간 경우 포함)
  NICKNAME_DUPLICATED(HttpStatus.CONFLICT, "USER_001", "이미 사용 중인 닉네임입니다."),
  // USER_002(닉네임 형식)는 요청 검증(COMMON_004)이 먼저 막아 쓰지 않는다
  // 약관 동의에서 필수 약관을 빼거나 거부함, 또는 필수 약관에 동의하지 않고 프로필을 저장함
  REQUIRED_TERMS_NOT_AGREED(HttpStatus.BAD_REQUEST, "USER_003", "필수 약관에 동의해 주세요."),
  USER_NOT_FOUND(HttpStatus.NOT_FOUND, "USER_005", "존재하지 않는 사용자입니다."),
  // 탈퇴를 막는 조건이 남아 있음 (다른 팀원이 있는 밴드의 대표자, 혼자인 밴드의 끝나지 않은 공연·취소 처리 대기).
  // 무엇이 막는지는 탈퇴 가능 여부 조회로 확인한다
  WITHDRAWAL_BLOCKED(HttpStatus.CONFLICT, "USER_006", "탈퇴하기 전에 정리해야 할 밴드·공연이 있습니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
