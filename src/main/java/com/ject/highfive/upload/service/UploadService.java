package com.ject.highfive.upload.service;

import com.ject.highfive.upload.config.UploadProperties;
import com.ject.highfive.upload.dto.PresignedUrlRequest;
import com.ject.highfive.upload.dto.PresignedUrlResponse;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

// 이미지 업로드 주소 발급 (JECT-247): 앱이 S3에 직접 올릴 presigned PUT URL과 다 올린 뒤 쓸 CloudFront 주소를 준다.
// 서버는 URL에 서명만 하고 파일을 받지 않는다. Content-Type·Content-Length를 서명에 넣어
// 요청과 다른 형식·크기로 올리면 S3가 거절한다
@Slf4j
@Service
public class UploadService {

  // 자주 쓰는 이미지 형식의 확장자. 목록에 없는 이미지 형식은 확장자 없이 저장한다 (Content-Type으로 구분)
  private static final Map<String, String> EXTENSIONS =
      Map.of(
          "image/jpeg", ".jpg",
          "image/jpg", ".jpg",
          "image/png", ".png",
          "image/gif", ".gif",
          "image/webp", ".webp",
          "image/heic", ".heic",
          "image/heif", ".heif",
          "image/bmp", ".bmp");

  // S3를 설정하기 전(로컬·리소스를 만들기 전)에 주는 가짜 주소. 앱 화면 흐름만 확인할 수 있다
  private static final String MOCK_UPLOAD_URL = "https://example.com/mock-upload-url";
  private static final String MOCK_PUBLIC_BASE_URL = "https://example.com";

  private final UploadProperties properties;
  private final S3Presigner presigner;
  private final Clock clock;

  public UploadService(
      UploadProperties properties, ObjectProvider<S3Presigner> presigner, Clock clock) {
    this.properties = properties;
    this.presigner = presigner.getIfAvailable();
    this.clock = clock;
    if (this.presigner == null) {
      log.warn("upload.bucket(IMAGE_BUCKET)이 비어 있어 이미지 업로드는 가짜 주소를 돌려줍니다.");
    } else if (properties.publicBaseUrlOrNull() == null) {
      // 버킷만 설정하면 앱이 받는 이미지 주소를 만들 수 없다. 깨진 주소가 저장되지 않게 기동을 멈춘다
      throw new IllegalStateException(
          "upload.bucket(IMAGE_BUCKET)을 설정했으면 "
              + "upload.public-base-url(IMAGE_PUBLIC_BASE_URL)도 필요합니다.");
    }
  }

  public PresignedUrlResponse issue(Long userId, PresignedUrlRequest request) {
    String key = objectKey(userId, request);
    LocalDateTime expiresAt =
        LocalDateTime.now(clock).plus(properties.urlExpiryOrDefault()).withNano(0);
    if (presigner == null) {
      return new PresignedUrlResponse(
          MOCK_UPLOAD_URL, publicUrl(MOCK_PUBLIC_BASE_URL, key), expiresAt);
    }
    PutObjectRequest put =
        PutObjectRequest.builder()
            .bucket(properties.bucket().strip())
            .key(key)
            .contentType(request.contentType())
            .contentLength(request.fileSize())
            .build();
    PresignedPutObjectRequest presigned =
        presigner.presignPutObject(
            PutObjectPresignRequest.builder()
                .signatureDuration(properties.urlExpiryOrDefault())
                .putObjectRequest(put)
                .build());
    return new PresignedUrlResponse(
        presigned.url().toString(), publicUrl(properties.publicBaseUrlOrNull(), key), expiresAt);
  }

  // {환경}/{용도 경로}/{회원 ID}/{무작위}.{확장자}
  String objectKey(Long userId, PresignedUrlRequest request) {
    String extension = EXTENSIONS.getOrDefault(request.contentType().toLowerCase(Locale.ROOT), "");
    return properties.keyPrefixOrDefault()
        + "/"
        + request.purpose().getPath()
        + "/"
        + userId
        + "/"
        + UUID.randomUUID()
        + extension;
  }

  private static String publicUrl(String baseUrl, String key) {
    return baseUrl + "/" + key;
  }
}
