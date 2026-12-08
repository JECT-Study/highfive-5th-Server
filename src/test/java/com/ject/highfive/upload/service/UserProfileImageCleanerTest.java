package com.ject.highfive.upload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.ject.highfive.upload.config.UploadProperties;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.S3Error;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

class UserProfileImageCleanerTest {

  private static UploadProperties properties(String bucket, String keyPrefix) {
    return new UploadProperties(
        bucket, keyPrefix, "https://cdn.example.com", "ap-northeast-2", Duration.ofMinutes(5));
  }

  @Test
  @DisplayName("회원 프로필 경로는 끝 슬래시까지 포함해 다른 회원 ID와 섞이지 않게 만든다")
  void buildsPrefixWithTrailingSlash() {
    UserProfileImageCleaner cleaner =
        new UserProfileImageCleaner(properties("highfive-bucket", "/dev/"), (S3Client) null);

    assertThat(cleaner.profilePrefix(7L)).isEqualTo("dev/users/profile/7/");
  }

  @Test
  @DisplayName("버킷이 설정되지 않은 환경(S3Client 없음)에서는 아무 작업 없이 건너뛴다")
  void skipsWhenBucketNotConfigured() {
    UserProfileImageCleaner cleaner =
        new UserProfileImageCleaner(properties("", "dev"), (S3Client) null);

    assertThatCode(() -> cleaner.deleteAllOf(7L)).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("여러 페이지에 걸친 회원의 프로필 사진 파일을 모두 조회해 삭제한다")
  void deletesAllPagesOfUserProfileObjects() {
    S3Client s3Client = mock(S3Client.class);
    UserProfileImageCleaner cleaner =
        new UserProfileImageCleaner(properties("highfive-bucket", "prod"), s3Client);
    given(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
        .willReturn(
            ListObjectsV2Response.builder()
                .contents(
                    S3Object.builder().key("prod/users/profile/42/old.jpg").build(),
                    S3Object.builder().key("prod/users/profile/42/new.png").build())
                .isTruncated(true)
                .nextContinuationToken("page-2")
                .build(),
            ListObjectsV2Response.builder()
                .contents(S3Object.builder().key("prod/users/profile/42/latest.webp").build())
                .isTruncated(false)
                .build());
    given(s3Client.deleteObjects(any(DeleteObjectsRequest.class)))
        .willReturn(DeleteObjectsResponse.builder().build());

    cleaner.deleteAllOf(42L);

    ArgumentCaptor<ListObjectsV2Request> listCaptor =
        ArgumentCaptor.forClass(ListObjectsV2Request.class);
    verify(s3Client, times(2)).listObjectsV2(listCaptor.capture());
    assertThat(listCaptor.getAllValues().get(0).bucket()).isEqualTo("highfive-bucket");
    assertThat(listCaptor.getAllValues().get(0).prefix()).isEqualTo("prod/users/profile/42/");
    assertThat(listCaptor.getAllValues().get(0).continuationToken()).isNull();
    assertThat(listCaptor.getAllValues().get(1).continuationToken()).isEqualTo("page-2");

    ArgumentCaptor<DeleteObjectsRequest> deleteCaptor =
        ArgumentCaptor.forClass(DeleteObjectsRequest.class);
    verify(s3Client, times(2)).deleteObjects(deleteCaptor.capture());
    assertThat(
            deleteCaptor.getAllValues().get(0).delete().objects().stream()
                .map(ObjectIdentifier::key)
                .toList())
        .containsExactly("prod/users/profile/42/old.jpg", "prod/users/profile/42/new.png");
    assertThat(
            deleteCaptor.getAllValues().get(1).delete().objects().stream()
                .map(ObjectIdentifier::key)
                .toList())
        .containsExactly("prod/users/profile/42/latest.webp");
  }

  @Test
  @DisplayName("isTruncated가 null이어도 예외 없이 조회된 파일을 삭제하고 종료한다")
  void handlesNullIsTruncatedSafely() {
    S3Client s3Client = mock(S3Client.class);
    UserProfileImageCleaner cleaner =
        new UserProfileImageCleaner(properties("highfive-bucket", "dev"), s3Client);
    given(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
        .willReturn(
            ListObjectsV2Response.builder()
                .contents(S3Object.builder().key("dev/users/profile/8/only.jpg").build())
                .build());
    given(s3Client.deleteObjects(any(DeleteObjectsRequest.class)))
        .willReturn(DeleteObjectsResponse.builder().build());

    assertThatCode(() -> cleaner.deleteAllOf(8L)).doesNotThrowAnyException();

    verify(s3Client, times(1)).listObjectsV2(any(ListObjectsV2Request.class));
    verify(s3Client, times(1)).deleteObjects(any(DeleteObjectsRequest.class));
  }

  @Test
  @DisplayName("지울 파일이 없으면 삭제 요청을 보내지 않는다")
  void doesNotCallDeleteWhenNoObjectsFound() {
    S3Client s3Client = mock(S3Client.class);
    UserProfileImageCleaner cleaner =
        new UserProfileImageCleaner(properties("highfive-bucket", "dev"), s3Client);
    given(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
        .willReturn(ListObjectsV2Response.builder().contents(List.of()).isTruncated(false).build());

    cleaner.deleteAllOf(5L);

    verify(s3Client, never()).deleteObjects(any(DeleteObjectsRequest.class));
  }

  @Test
  @DisplayName("S3 예외나 일부 삭제 실패가 나도 예외를 던지지 않고 탈퇴를 성공시킨다")
  void swallowsS3Errors() {
    S3Client s3Client = mock(S3Client.class);
    UserProfileImageCleaner cleaner =
        new UserProfileImageCleaner(properties("highfive-bucket", "dev"), s3Client);
    given(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
        .willThrow(S3Exception.builder().message("Access Denied").statusCode(403).build());

    assertThatCode(() -> cleaner.deleteAllOf(9L)).doesNotThrowAnyException();

    S3Client partialFailClient = mock(S3Client.class);
    UserProfileImageCleaner partialCleaner =
        new UserProfileImageCleaner(properties("highfive-bucket", "dev"), partialFailClient);
    given(partialFailClient.listObjectsV2(any(ListObjectsV2Request.class)))
        .willReturn(
            ListObjectsV2Response.builder()
                .contents(S3Object.builder().key("dev/users/profile/9/a.jpg").build())
                .isTruncated(false)
                .build());
    given(partialFailClient.deleteObjects(any(DeleteObjectsRequest.class)))
        .willReturn(
            DeleteObjectsResponse.builder()
                .errors(S3Error.builder().key("dev/users/profile/9/a.jpg").code("Error").build())
                .build());

    assertThatCode(() -> partialCleaner.deleteAllOf(9L)).doesNotThrowAnyException();
  }
}
