package com.ject.highfive.upload.validation;

import com.ject.highfive.upload.config.UploadProperties;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.regex.Pattern;

// Spring이 만드는 검증기라 설정을 주입받는다 (MVC의 @Valid)
public class UploadedImageUrlValidator implements ConstraintValidator<UploadedImageUrl, String> {

  // 업로드 URL 발급 API가 만드는 키에 쓰는 글자만 받는다 (영문·숫자·.·_·-·/).
  // 쿼리(?)·조각(#)·퍼센트 인코딩·역슬래시가 섞인 주소는 막는다
  private static final Pattern KEY_CHARS = Pattern.compile("[A-Za-z0-9._/-]+");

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
    String key = value.substring(prefix.length());
    return KEY_CHARS.matcher(key).matches()
        && !key.contains("..")
        && !key.contains("//")
        && !key.startsWith("/")
        && !key.endsWith("/");
  }
}
