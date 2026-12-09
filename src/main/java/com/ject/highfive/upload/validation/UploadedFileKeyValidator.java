package com.ject.highfive.upload.validation;

import com.ject.highfive.upload.config.UploadProperties;
import com.ject.highfive.upload.dto.UploadPurpose;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

// Spring이 만드는 검증기라 설정을 주입받는다 (MVC의 @Valid)
public class UploadedFileKeyValidator implements ConstraintValidator<UploadedFileKey, String> {

  private final UploadProperties properties;
  private UploadPurpose purpose;

  public UploadedFileKeyValidator(UploadProperties properties) {
    this.properties = properties;
  }

  @Override
  public void initialize(UploadedFileKey annotation) {
    this.purpose = annotation.value();
  }

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    // 빈 값은 같은 필드의 @NotBlank가 알려 준다
    if (value == null || value.isBlank() || properties.publicBaseUrlOrNull() == null) {
      return true;
    }
    String prefix = properties.keyPrefixOrDefault() + "/" + purpose.getPath() + "/";
    return value.startsWith(prefix) && UploadKeys.isSafe(value.substring(prefix.length()));
  }
}
