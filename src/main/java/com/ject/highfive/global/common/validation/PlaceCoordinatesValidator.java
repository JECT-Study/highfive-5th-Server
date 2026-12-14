package com.ject.highfive.global.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class PlaceCoordinatesValidator
    implements ConstraintValidator<ValidPlaceCoordinates, PlaceCoordinatesHolder> {

  @Override
  public boolean isValid(PlaceCoordinatesHolder request, ConstraintValidatorContext context) {
    boolean hasLatitude = request.latitude() != null;
    if (hasLatitude != (request.longitude() != null)) {
      return reject(context, "위도와 경도는 함께 보내거나 함께 비워야 합니다.");
    }
    if (hasLatitude && request.place() == null) {
      return reject(context, "장소가 미정이면 위도와 경도도 비워야 합니다.");
    }
    return true;
  }

  private boolean reject(ConstraintValidatorContext context, String message) {
    context.disableDefaultConstraintViolation();
    context
        .buildConstraintViolationWithTemplate(message)
        .addPropertyNode("latitude")
        .addConstraintViolation();
    return false;
  }
}
