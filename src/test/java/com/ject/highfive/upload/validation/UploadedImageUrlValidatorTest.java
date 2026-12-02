package com.ject.highfive.upload.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.upload.config.UploadProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UploadedImageUrlValidatorTest {

  private static UploadedImageUrlValidator validator(String publicBaseUrl) {
    return new UploadedImageUrlValidator(
        new UploadProperties("bucket", "dev", publicBaseUrl, null, null));
  }

  @Test
  @DisplayName("CloudFront 주소를 설정했으면 그 주소로 시작하는 이미지만 받는다")
  void onlyConfiguredCloudFront() {
    UploadedImageUrlValidator validator = validator("https://d1.cloudfront.net/");

    assertThat(validator.isValid("https://d1.cloudfront.net/dev/users/profile/7/a.jpg", null))
        .isTrue();
    assertThat(validator.isValid("https://evil.example.com/a.jpg", null)).isFalse();
    // 같은 글자로 시작하는 다른 호스트는 막는다
    assertThat(validator.isValid("https://d1.cloudfront.net.evil.com/a.jpg", null)).isFalse();
    assertThat(validator.isValid("http://d1.cloudfront.net/a.jpg", null)).isFalse();
  }

  @Test
  @DisplayName("값이 없으면 통과하고, 주소를 설정하지 않은 환경에서는 검사하지 않는다")
  void skipsWhenEmptyOrNotConfigured() {
    assertThat(validator("https://d1.cloudfront.net").isValid(null, null)).isTrue();
    assertThat(validator("https://d1.cloudfront.net").isValid(" ", null)).isTrue();
    assertThat(validator(null).isValid("https://any.example.com/a.jpg", null)).isTrue();
    assertThat(validator("").isValid("https://any.example.com/a.jpg", null)).isTrue();
  }
}
