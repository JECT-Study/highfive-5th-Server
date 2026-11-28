package com.ject.highfive.global.exception;

import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

// DB 무결성 오류가 특정 UNIQUE 제약 때문인지 판단한다 (닉네임·밴드 이름 동시 저장 충돌을 4xx로 바꿀 때).
// 제약 이름의 대소문자·스키마 접두사는 DB마다 달라(H2: PUBLIC.UK_..._INDEX_4) 포함 여부로 본다
public final class ConstraintViolations {

  private ConstraintViolations() {}

  public static boolean isViolationOf(DataIntegrityViolationException e, String constraintName) {
    String target = constraintName.toLowerCase(Locale.ROOT);
    for (Throwable cause = e; cause != null; cause = cause.getCause()) {
      String name =
          cause instanceof ConstraintViolationException violation
              ? violation.getConstraintName()
              : cause.getMessage();
      if (name != null && name.toLowerCase(Locale.ROOT).contains(target)) {
        return true;
      }
    }
    return false;
  }
}
