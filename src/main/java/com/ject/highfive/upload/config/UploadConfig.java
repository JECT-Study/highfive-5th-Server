package com.ject.highfive.upload.config;

import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration
@EnableConfigurationProperties(UploadProperties.class)
public class UploadConfig {

  private static final Duration S3_CONNECT_TIMEOUT = Duration.ofSeconds(3);
  private static final Duration S3_SOCKET_TIMEOUT = Duration.ofSeconds(5);

  // 버킷을 설정했을 때만 만든다. 자격 증명은 액세스 키 없이 기본 체인으로 받는다
  // (dev 서버는 EC2 인스턴스 역할, 로컬에서 시험할 때는 AWS CLI 프로필)
  @Bean(destroyMethod = "close")
  @ConditionalOnExpression("'${upload.bucket:}'.trim().length() > 0")
  S3Presigner s3Presigner(UploadProperties properties) {
    return S3Presigner.builder()
        .region(Region.of(properties.regionOrDefault()))
        .credentialsProvider(DefaultCredentialsProvider.builder().build())
        .build();
  }

  // 탈퇴 회원의 프로필 사진 파일을 지울 때 쓴다. 버킷을 설정했을 때만 만든다
  @Bean(destroyMethod = "close")
  @ConditionalOnExpression("'${upload.bucket:}'.trim().length() > 0")
  S3Client s3Client(UploadProperties properties) {
    return S3Client.builder()
        .region(Region.of(properties.regionOrDefault()))
        .credentialsProvider(DefaultCredentialsProvider.builder().build())
        .httpClientBuilder(
            UrlConnectionHttpClient.builder()
                .connectionTimeout(S3_CONNECT_TIMEOUT)
                .socketTimeout(S3_SOCKET_TIMEOUT))
        .build();
  }
}
