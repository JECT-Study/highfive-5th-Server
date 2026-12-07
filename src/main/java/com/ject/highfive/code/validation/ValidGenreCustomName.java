package com.ject.highfive.code.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 장르 기타(ETC)와 직접 입력 값의 짝을 검사한다 (GenreCustomNameHolder에 붙인다).
// 오류는 genreCustomName 필드에 붙어 COMMON_004 errors로 나간다
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = GenreCustomNameValidator.class)
public @interface ValidGenreCustomName {

  String message() default "직접 입력 값이 올바르지 않습니다.";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
