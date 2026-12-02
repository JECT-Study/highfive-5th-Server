package com.ject.highfive.code.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 활동 지역의 시·도와 시·군·구 짝을 검사한다 (DistrictHolder에 붙인다, 결정 BE-DEC-94).
// 오류는 districtCodes 필드에 붙어 COMMON_004 errors로 나간다
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = DistrictsValidator.class)
public @interface ValidDistricts {

  String message() default "활동 지역의 시·군·구가 올바르지 않습니다.";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
