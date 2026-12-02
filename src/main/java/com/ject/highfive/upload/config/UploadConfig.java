package com.ject.highfive.upload.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration
@EnableConfigurationProperties(UploadProperties.class)
public class UploadConfig {

  // 버킷을 설정했을 때만 만든다. 자격 증명은 액세스 키 없이 기본 체인으로 받는다
  // (dev 서버는 EC2 인스턴스 역할, 로컬에서 시험할 때는 AWS CLI 프로필)
  @Bean(destroyMethod = "close")
  @ConditionalOnExpression("'${upload.bucket:}'.trim().length() > 0")
  S3Presigner s3Presigner(UploadProperties properties) {
    String region = properties.region();
    return S3Presigner.builder()
        .region(Region.of(region == null || region.isBlank() ? "ap-northeast-2" : region))
        .credentialsProvider(DefaultCredentialsProvider.builder().build())
        .build();
  }
}
