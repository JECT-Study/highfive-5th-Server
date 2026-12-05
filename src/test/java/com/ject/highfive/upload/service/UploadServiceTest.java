package com.ject.highfive.upload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.upload.config.UploadProperties;
import com.ject.highfive.upload.dto.PresignedUrlRequest;
import com.ject.highfive.upload.dto.PresignedUrlResponse;
import com.ject.highfive.upload.dto.UploadPurpose;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

// presigned URL은 서버에서 서명만 계산하므로 실제 AWS 없이 가짜 자격 증명으로 확인할 수 있다
class UploadServiceTest {

  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-03T01:00:00Z"), SEOUL);
  private static final UploadProperties S3_ENABLED =
      new UploadProperties(
          "highfive-images", "dev", "https://cdn.test/", "ap-northeast-2", Duration.ofMinutes(5));

  private final S3Presigner presigner =
      S3Presigner.builder()
          .region(Region.AP_NORTHEAST_2)
          .credentialsProvider(
              StaticCredentialsProvider.create(AwsBasicCredentials.create("AKIATEST", "secret")))
          .build();

  @AfterEach
  void close() {
    presigner.close();
  }

  private static UploadService service(UploadProperties properties, S3Presigner presigner) {
    StaticListableBeanFactory beans = new StaticListableBeanFactory();
    if (presigner != null) {
      beans.addBean("s3Presigner", presigner);
    }
    return new UploadService(properties, beans.getBeanProvider(S3Presigner.class), CLOCK);
  }

  private static PresignedUrlRequest request(UploadPurpose purpose, String contentType) {
    return new PresignedUrlRequest(purpose, contentType, 1_048_576L);
  }

  @Test
  @DisplayName("버킷의 {환경}/{용도}/{회원}/{무작위}.{확장자}에 올릴 PUT URL과 같은 경로의 CloudFront 주소를 준다")
  void issuesPresignedPutUrl() {
    PresignedUrlResponse response =
        service(S3_ENABLED, presigner).issue(7L, request(UploadPurpose.USER_PROFILE, "image/jpeg"));

    URI upload = URI.create(response.uploadUrl());
    assertThat(upload.getHost()).isEqualTo("highfive-images.s3.ap-northeast-2.amazonaws.com");
    assertThat(upload.getPath()).matches("/dev/users/profile/7/[0-9a-f-]{36}\\.jpg");
    // 형식·크기를 서명에 넣어 요청과 다르게 올리면 S3가 거절한다
    assertThat(upload.getQuery())
        .contains("X-Amz-Expires=300", "X-Amz-Signature=")
        .contains("content-length", "content-type");
    assertThat(response.fileUrl()).isEqualTo("https://cdn.test" + upload.getPath());
    assertThat(response.expiresAt()).isEqualTo(LocalDateTime.of(2026, 12, 3, 10, 5));
  }

  @Test
  @DisplayName("용도별 경로가 다르고, 목록에 없는 이미지 형식은 확장자 없이 저장한다")
  void pathByPurposeAndExtension() {
    UploadService service = service(S3_ENABLED, presigner);

    assertThat(service.issue(7L, request(UploadPurpose.BAND_PROFILE, "image/PNG")).fileUrl())
        .matches("https://cdn\\.test/dev/bands/profile/7/[0-9a-f-]{36}\\.png");
    assertThat(service.issue(7L, request(UploadPurpose.BAND_PHOTO, "image/x-icon")).fileUrl())
        .matches("https://cdn\\.test/dev/bands/photos/7/[0-9a-f-]{36}");
  }

  @Test
  @DisplayName("버킷을 설정하지 않았으면 S3 없이 가짜 주소를 준다 (경로 규칙은 같음)")
  void mockWithoutBucket() {
    UploadProperties noBucket = new UploadProperties(null, null, null, null, null);

    PresignedUrlResponse response =
        service(noBucket, null).issue(7L, request(UploadPurpose.USER_PROFILE, "image/webp"));

    assertThat(response.uploadUrl()).isEqualTo("https://example.com/mock-upload-url");
    assertThat(response.fileUrl())
        .matches("https://example\\.com/dev/users/profile/7/[0-9a-f-]{36}\\.webp");
    assertThat(response.expiresAt()).isEqualTo(LocalDateTime.of(2026, 12, 3, 10, 5));
  }

  @Test
  @DisplayName("버킷만 설정하고 CloudFront 주소가 없으면 깨진 주소를 주지 않도록 시작하지 않는다")
  void failsWithoutPublicBaseUrl() {
    UploadProperties noBaseUrl = new UploadProperties("highfive-images", "dev", " ", null, null);

    assertThatThrownBy(() -> service(noBaseUrl, presigner))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("IMAGE_PUBLIC_BASE_URL");
  }

  @Test
  @DisplayName("환경 경로와 CloudFront 주소의 앞뒤 /는 떼고 쓴다")
  void normalizesSlashes() {
    UploadProperties slashes =
        new UploadProperties("highfive-images", " /dev/ ", "https://cdn.test//", null, null);

    assertThat(
            service(slashes, presigner)
                .issue(7L, request(UploadPurpose.USER_PROFILE, "image/png"))
                .fileUrl())
        .matches("https://cdn\\.test/dev/users/profile/7/[0-9a-f-]{36}\\.png");
  }
}
