package com.ject.highfive.upload.service;

import com.ject.highfive.upload.config.UploadProperties;
import com.ject.highfive.upload.dto.UploadPurpose;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.S3Object;

// 탈퇴한 회원의 프로필 사진 파일을 S3에서 전부 지운다 ({환경}/users/profile/{회원 ID}/).
// 이전에 바꾼 사진까지 함께 지우며, 밴드 사진(bands/*)은 밴드 자료라 지우지 않는다.
// 버킷을 설정하지 않은 환경에서는 건너뛰고, S3 오류가 나도 탈퇴는 성공하도록 로그만 남긴다
@Slf4j
@Service
public class UserProfileImageCleaner {

  private final UploadProperties properties;
  private final S3Client s3Client;

  @Autowired
  public UserProfileImageCleaner(UploadProperties properties, ObjectProvider<S3Client> s3Client) {
    this(properties, s3Client.getIfAvailable());
  }

  // 테스트에서 가짜 S3Client를 직접 주입하기 위한 생성자
  UserProfileImageCleaner(UploadProperties properties, S3Client s3Client) {
    this.properties = properties;
    this.s3Client = s3Client;
  }

  public void deleteAllOf(Long userId) {
    if (s3Client == null || !properties.s3Enabled()) {
      return;
    }
    String bucket = properties.bucket().strip();
    String prefix = profilePrefix(userId);
    try {
      String continuationToken = null;
      do {
        ListObjectsV2Response listed =
            s3Client.listObjectsV2(
                ListObjectsV2Request.builder()
                    .bucket(bucket)
                    .prefix(prefix)
                    .continuationToken(continuationToken)
                    .build());
        List<ObjectIdentifier> targets =
            listed.contents().stream()
                .map(S3Object::key)
                .map(key -> ObjectIdentifier.builder().key(key).build())
                .toList();
        if (!targets.isEmpty()) {
          DeleteObjectsResponse deleted =
              s3Client.deleteObjects(
                  DeleteObjectsRequest.builder()
                      .bucket(bucket)
                      .delete(Delete.builder().objects(targets).quiet(true).build())
                      .build());
          if (deleted != null && deleted.hasErrors()) {
            log.warn(
                "탈퇴 회원 프로필 사진 일부를 S3에서 지우지 못했습니다. userId={}, failedCount={}",
                userId,
                deleted.errors().size());
          }
        }
        continuationToken =
            Boolean.TRUE.equals(listed.isTruncated()) ? listed.nextContinuationToken() : null;
      } while (continuationToken != null);
    } catch (RuntimeException e) {
      log.warn("탈퇴 회원 프로필 사진을 S3에서 지우지 못했습니다. userId={}", userId, e);
    }
  }

  // 끝에 /를 붙여 다른 회원(예: userId=1과 10)의 경로가 섞이지 않게 한다
  String profilePrefix(Long userId) {
    return properties.keyPrefixOrDefault()
        + "/"
        + UploadPurpose.USER_PROFILE.getPath()
        + "/"
        + userId
        + "/";
  }
}
