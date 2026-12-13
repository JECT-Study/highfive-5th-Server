package com.ject.highfive.global.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

// 브라우저(웹 클라이언트)에서 REST API를 부를 수 있는 출처 목록. 환경변수 CORS_ALLOWED_ORIGIN_PATTERNS(쉼표 구분)
// 비어 있으면 CORS를 열지 않는다(모바일 앱은 Origin을 보내지 않아 영향 없음).
// 출처는 끝의 /를 뺀 형태(https://example.com)이고, 서브도메인은 와일드카드(https://*.example.com)로 쓴다
@ConfigurationProperties(prefix = "cors")
public record CorsProperties(List<String> allowedOriginPatterns) {

  public CorsProperties {
    allowedOriginPatterns =
        allowedOriginPatterns == null
            ? List.of()
            : allowedOriginPatterns.stream()
                .map(String::strip)
                .map(CorsProperties::withoutTrailingSlash)
                .filter(pattern -> !pattern.isEmpty())
                .toList();
  }

  // 브라우저가 보내는 Origin에는 끝의 /가 없어서, 실수로 붙인 /는 빼 준다
  private static String withoutTrailingSlash(String pattern) {
    String result = pattern;
    while (result.endsWith("/")) {
      result = result.substring(0, result.length() - 1);
    }
    return result;
  }
}
