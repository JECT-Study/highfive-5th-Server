package com.ject.highfive.upload.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class UploadConfigTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(UploadConfig.class);

  @Test
  @DisplayName("버킷을 설정했을 때만 S3 서명기와 S3Client를 만든다 (비었거나 공백이면 가짜 주소 모드)")
  void s3BeansOnlyWithBucket() {
    runner.run(
        context -> {
          assertThat(context).doesNotHaveBean(S3Presigner.class);
          assertThat(context).doesNotHaveBean(S3Client.class);
        });
    runner
        .withPropertyValues("upload.bucket=  ")
        .run(
            context -> {
              assertThat(context).doesNotHaveBean(S3Presigner.class);
              assertThat(context).doesNotHaveBean(S3Client.class);
            });
    runner
        .withPropertyValues("upload.bucket=highfive-images", "upload.region= ap-northeast-2 ")
        .run(
            context -> {
              assertThat(context).hasSingleBean(S3Presigner.class);
              assertThat(context).hasSingleBean(S3Client.class);
            });
  }
}
