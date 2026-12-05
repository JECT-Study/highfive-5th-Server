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
  private static final String DEFAULT_KEY_PREFIX = "dev";
  private static final String DEFAULT_REGION = "ap-northeast-2";

  public boolean s3Enabled() {
    return bucket != null && !bucket.isBlank();
  }

  // 앞뒤 /를 뗀 환경 경로. "/dev/"로 적어도 키에 //가 생기지 않아 역할 정책(dev/*)과 맞는다
  public String keyPrefixOrDefault() {
    String trimmed = keyPrefix == null ? "" : keyPrefix.strip().replaceAll("^/+|/+$", "");
    return trimmed.isEmpty() ? DEFAULT_KEY_PREFIX : trimmed;
  }

  // 끝의 /를 모두 뗀 CloudFront 주소. 설정하지 않았으면 null
  public String publicBaseUrlOrNull() {
    String trimmed = publicBaseUrl == null ? "" : publicBaseUrl.strip().replaceAll("/+$", "");
    return trimmed.isEmpty() ? null : trimmed;
  }

  public String regionOrDefault() {
    return region == null || region.isBlank() ? DEFAULT_REGION : region.strip();
  }

  public Duration urlExpiryOrDefault() {
    return urlExpiry == null ? DEFAULT_EXPIRY : urlExpiry;
  }
}
