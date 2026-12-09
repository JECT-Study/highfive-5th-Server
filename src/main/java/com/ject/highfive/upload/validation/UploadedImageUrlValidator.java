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
    if (baseUrl == null) {
      return true;
    }
    // http(s) 형식이 아닌 값은 같은 필드의 @Pattern이 알려 주므로 오류를 겹쳐 내지 않는다
    if (!value.startsWith("http://") && !value.startsWith("https://")) {
      return true;
    }
    String prefix = baseUrl + "/" + properties.keyPrefixOrDefault() + "/";
    if (!value.startsWith(prefix)) {
      return false;
    }
    return UploadKeys.isSafe(value.substring(prefix.length()));
  }
}
