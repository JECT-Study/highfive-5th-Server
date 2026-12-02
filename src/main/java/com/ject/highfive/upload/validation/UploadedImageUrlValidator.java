package com.ject.highfive.upload.validation;

import com.ject.highfive.upload.config.UploadProperties;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

// Spring이 만드는 검증기라 설정을 주입받는다 (MVC의 @Valid)
public class UploadedImageUrlValidator implements ConstraintValidator<UploadedImageUrl, String> {

  private final UploadProperties properties;

  public UploadedImageUrlValidator(UploadProperties properties) {
    this.properties = properties;
  }

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    if (value == null || value.isBlank()) {
      return true;
    }
    String baseUrl = properties.publicBaseUrlOrNull();
    return baseUrl == null || value.startsWith(baseUrl + "/");
  }
}
