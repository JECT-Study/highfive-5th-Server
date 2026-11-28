package com.ject.highfive.global.exception;

import java.util.Locale;
import java.util.regex.Pattern;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

// DB 무결성 오류가 특정 UNIQUE 제약 때문인지 판단한다 (닉네임·밴드 이름 동시 저장 충돌을 4xx로 바꿀 때).
// DB마다 제약 이름 표기가 달라 아래를 같은 이름으로 본다
// - MySQL: users.uk_users_nickname (테이블 접두사) / H2: PUBLIC.UK_USERS_NICKNAME_INDEX_4 (스키마 접두사·인덱스
// 접미사)
// 이름이 다른 제약(uk_foo와 uk_foo_bar)은 구분한다
public final class ConstraintViolations {

  // H2가 자동 인덱스 이름 끝에 붙이는 번호는 16진수다 (_INDEX_4, _INDEX_A, _INDEX_1C …)
  private static final String H2_INDEX_SUFFIX = "_index_[0-9a-f]+";

  private ConstraintViolations() {}

  public static boolean isViolationOf(DataIntegrityViolationException e, String constraintName) {
    if (constraintName == null || constraintName.isBlank()) {
      return false;
    }
    String target = constraintName.toLowerCase(Locale.ROOT);
    // Hibernate가 제약 이름을 알아냈으면 그 값만으로 판단한다
    for (Throwable cause = e; cause != null; cause = cause.getCause()) {
      if (cause instanceof ConstraintViolationException violation
          && violation.getConstraintName() != null
          && !violation.getConstraintName().isBlank()) {
        return sameConstraint(violation.getConstraintName(), target);
      }
    }
    // 이름을 못 알아낸 경우에만 메시지에서 제약 이름을 단어 단위로 찾는다
    Pattern inMessage =
        Pattern.compile(
            "(^|[^a-z0-9_])" + Pattern.quote(target) + "(" + H2_INDEX_SUFFIX + ")?([^a-z0-9_]|$)");
    for (Throwable cause = e; cause != null; cause = cause.getCause()) {
      String message = cause.getMessage();
      if (message != null && inMessage.matcher(message.toLowerCase(Locale.ROOT)).find()) {
        return true;
      }
    }
    return false;
  }

  private static boolean sameConstraint(String reported, String target) {
    String name = reported.toLowerCase(Locale.ROOT);
    name = name.substring(name.lastIndexOf('.') + 1);
    return name.equals(target) || name.matches(Pattern.quote(target) + H2_INDEX_SUFFIX);
  }
}
