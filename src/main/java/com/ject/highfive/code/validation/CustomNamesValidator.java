package com.ject.highfive.code.validation;

import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.PositionCode;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

// 직접 입력 값 규칙은 CustomNameRule에 있다 (공연 장르 검증과 같이 쓴다)
class CustomNamesValidator implements ConstraintValidator<ValidCustomNames, CustomNameHolder> {

  @Override
  public boolean isValid(CustomNameHolder request, ConstraintValidatorContext context) {
    context.disableDefaultConstraintViolation();
    boolean genreValid =
        CustomNameRule.check(
            context,
            "genreCustomName",
            "장르 기타(ETC)",
            CustomNameRule.contains(request.genreCodes(), GenreCode.ETC.name()),
            request.genreCustomName());
    boolean positionValid =
        CustomNameRule.check(
            context,
            "positionCustomName",
            "포지션 직접입력(CUSTOM)",
            CustomNameRule.contains(request.positionCodes(), PositionCode.CUSTOM.name()),
            request.positionCustomName());
    return genreValid && positionValid;
  }
}
