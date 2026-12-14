package com.ject.highfive.global.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 위도·경도는 함께 있거나 함께 없어야 하고, 장소가 미정(null)이면 둘 다 없어야 한다
// (PlaceCoordinatesHolder에 붙인다). 오류는 latitude 필드에 붙어 COMMON_004 errors로 나간다
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PlaceCoordinatesValidator.class)
public @interface ValidPlaceCoordinates {

  String message() default "위도와 경도가 올바르지 않습니다.";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
