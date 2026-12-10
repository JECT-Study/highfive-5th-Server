package com.ject.highfive.moderation.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ModerationErrorCode implements ErrorCode {
  BANNED_WORD(HttpStatus.BAD_REQUEST, "MODERATION_001", "사용할 수 없는 단어가 포함돼 있어요.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
