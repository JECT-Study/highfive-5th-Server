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
  @DisplayName("이 환경의 경로 뒤에 업로드 키 형식이 와야 한다 (빈 경로·다른 환경·.. ·쿼리·인코딩 거절)")
  void onlyUploadKeyPath() {
    UploadedImageUrlValidator validator = validator("https://d1.cloudfront.net");
    String base = "https://d1.cloudfront.net/";

    assertThat(
            validator.isValid(
                base + "dev/bands/photos/7/0f8fad5b-d9cb-469f-a165-70867728950e.png", null))
        .isTrue();
    assertThat(validator.isValid(base, null)).isFalse();
    assertThat(validator.isValid(base + "dev/", null)).isFalse();
    assertThat(validator.isValid(base + "prod/users/profile/7/a.jpg", null)).isFalse();
    assertThat(validator.isValid(base + "dev/../prod/a.jpg", null)).isFalse();
    assertThat(validator.isValid(base + "dev//a.jpg", null)).isFalse();
    assertThat(validator.isValid(base + "dev/a.jpg?x=1", null)).isFalse();
    assertThat(validator.isValid(base + "dev/a.jpg#x", null)).isFalse();
    assertThat(validator.isValid(base + "dev/%2e%2e/a.jpg", null)).isFalse();
    assertThat(validator.isValid(base + "dev/a\\b.jpg", null)).isFalse();
  }

  @Test
  @DisplayName("http(s) 형식이 아닌 값은 @Pattern에 맡겨 오류를 겹쳐 내지 않는다")
  void leavesNonLinkToPattern() {
    assertThat(validator("https://d1.cloudfront.net").isValid("not-a-url", null)).isTrue();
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
