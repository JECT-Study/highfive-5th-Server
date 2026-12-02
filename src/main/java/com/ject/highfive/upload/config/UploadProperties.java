package com.ject.highfive.upload.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

// 이미지 업로드 설정 (JECT-247). 값은 환경변수로 받는다
// - bucket: 이미지 S3 버킷. 비어 있으면 S3 없이 가짜 업로드 주소를 준다 (로컬·리소스를 만들기 전)
// - keyPrefix: 환경별 경로 (dev/·prod/)
// - publicBaseUrl: 업로드한 이미지를 읽는 CloudFront 주소 (https://xxxx.cloudfront.net).
//   비어 있지 않으면 프로필·밴드 사진 주소는 이 주소로 시작해야 한다
@ConfigurationProperties("upload")
public record UploadProperties(
    String bucket, String keyPrefix, String publicBaseUrl, String region, Duration urlExpiry) {

  private static final Duration DEFAULT_EXPIRY = Duration.ofMinutes(5);

  public boolean s3Enabled() {
    return bucket != null && !bucket.isBlank();
  }

  public String keyPrefixOrDefault() {
    return keyPrefix == null || keyPrefix.isBlank() ? "dev" : keyPrefix.strip();
  }

  // 끝의 /를 뗀 CloudFront 주소. 설정하지 않았으면 null
  public String publicBaseUrlOrNull() {
    if (publicBaseUrl == null || publicBaseUrl.isBlank()) {
      return null;
    }
    String trimmed = publicBaseUrl.strip();
    return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
  }

  public Duration urlExpiryOrDefault() {
    return urlExpiry == null ? DEFAULT_EXPIRY : urlExpiry;
  }
}
