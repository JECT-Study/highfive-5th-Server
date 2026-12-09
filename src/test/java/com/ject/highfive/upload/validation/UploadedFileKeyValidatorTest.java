package com.ject.highfive.upload.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.upload.config.UploadProperties;
import com.ject.highfive.upload.dto.UploadPurpose;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UploadedFileKeyValidatorTest {

  private static UploadedFileKeyValidator validator(String publicBaseUrl, UploadPurpose purpose) {
    UploadedFileKeyValidator validator =
        new UploadedFileKeyValidator(
            new UploadProperties("bucket", "dev", publicBaseUrl, null, null));
    validator.initialize(annotation(purpose));
    return validator;
  }

  private static UploadedFileKey annotation(UploadPurpose purpose) {
    return new UploadedFileKey() {
      @Override
      public UploadPurpose value() {
        return purpose;
      }

      @Override
      public String message() {
        return "";
      }

      @Override
      public Class<?>[] groups() {
        return new Class<?>[0];
      }

      @Override
      public Class<? extends jakarta.validation.Payload>[] payload() {
        return new Class[0];
      }

      @Override
      public Class<UploadedFileKey> annotationType() {
        return UploadedFileKey.class;
      }
    };
  }

  @Test
  @DisplayName("그 용도 경로로 업로드 API가 만든 키만 통과한다")
  void acceptsOnlyKeysOfPurpose() {
    UploadedFileKeyValidator files = validator("https://cdn.example.com", UploadPurpose.FEED_FILE);

    assertThat(files.isValid("dev/feeds/files/12/3f2a9c1e.pdf", null)).isTrue();
    assertThat(files.isValid("dev/feeds/images/12/3f2a9c1e.jpg", null)).isFalse();
    assertThat(files.isValid("prod/feeds/files/12/3f2a9c1e.pdf", null)).isFalse();
    assertThat(files.isValid("feed/setlist.pdf", null)).isFalse();
    assertThat(files.isValid("dev/feeds/files/../users/profile/1/a.jpg", null)).isFalse();
    assertThat(files.isValid("dev/feeds/files/12/a.pdf?x=1", null)).isFalse();
  }

  @Test
  @DisplayName("빈 값은 @NotBlank에 맡기고, CloudFront 주소가 없는 환경에서는 검사하지 않는다")
  void skipsBlankAndUnconfigured() {
    assertThat(validator("https://cdn.example.com", UploadPurpose.FEED_IMAGE).isValid("", null))
        .isTrue();
    assertThat(validator(null, UploadPurpose.FEED_IMAGE).isValid("feed/a.jpg", null)).isTrue();
  }
}
