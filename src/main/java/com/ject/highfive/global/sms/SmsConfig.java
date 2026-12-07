package com.ject.highfive.global.sms;

import java.time.Clock;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(SmsProperties.class)
public class SmsConfig {

  // 키·시크릿·발신번호를 모두 설정했을 때만 솔라피로 보낸다.
  // 하나라도 비면 로그로만 남겨 로컬·테스트·CI에서 문자가 나가지 않는다
  @Bean
  SmsSender smsSender(SmsProperties properties, Clock clock) {
    if (!properties.enabled()) {
      return new LoggingSmsSender();
    }
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofSeconds(3));
    requestFactory.setReadTimeout(Duration.ofSeconds(5));
    RestClient.Builder builder =
        RestClient.builder().baseUrl(properties.baseUrlOrDefault()).requestFactory(requestFactory);
    return new SolapiSmsSender(properties, builder, clock);
  }
}
