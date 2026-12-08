package com.ject.highfive.global.sms;

import org.springframework.boot.context.properties.ConfigurationProperties;

// 문자 발송 설정 (솔라피, JECT-113). 값은 환경변수로 받는다.
// 키·시크릿·발신번호가 모두 있어야 실제로 보내고, 하나라도 비면 로그로만 남긴다
@ConfigurationProperties("sms")
public record SmsProperties(String apiKey, String apiSecret, String sender, String baseUrl) {

  private static final String DEFAULT_BASE_URL = "https://api.solapi.com";

  public boolean enabled() {
    return hasText(apiKey) && hasText(apiSecret) && hasText(sender);
  }

  // 솔라피는 숫자만 받는다
  public String senderDigits() {
    return sender.replace("-", "").strip();
  }

  public String baseUrlOrDefault() {
    return hasText(baseUrl) ? baseUrl.strip().replaceAll("/+$", "") : DEFAULT_BASE_URL;
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }
}
