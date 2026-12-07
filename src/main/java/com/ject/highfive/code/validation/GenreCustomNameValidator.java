package com.ject.highfive.code.validation;

import com.ject.highfive.code.entity.GenreCode;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class GenreCustomNameValidator
    implements ConstraintValidator<ValidGenreCustomName, GenreCustomNameHolder> {

  @Override
  public boolean isValid(GenreCustomNameHolder request, ConstraintValidatorContext context) {
    context.disableDefaultConstraintViolation();
    return CustomNameRule.check(
        context,
        "genreCustomName",
        "장르 기타(ETC)",
        CustomNameRule.contains(request.genreCodes(), GenreCode.ETC.name()),
        request.genreCustomName());
  }
}
