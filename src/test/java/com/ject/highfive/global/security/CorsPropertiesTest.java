package com.ject.highfive.global.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CorsPropertiesTest {

  @Test
  @DisplayName("설정이 없으면 빈 목록이다")
  void nullBecomesEmpty() {
    assertThat(new CorsProperties(null).allowedOriginPatterns()).isEmpty();
    assertThat(new CorsProperties(List.of()).allowedOriginPatterns()).isEmpty();
  }

  @Test
  @DisplayName("공백·빈 값은 빼고, 끝의 /는 없앤다")
  void normalizesPatterns() {
    CorsProperties properties =
        new CorsProperties(
            Arrays.asList(
                " https://a.example.com/ ",
                "",
                "  ",
                "https://*.b.example.com",
                "http://c.test//"));

    assertThat(properties.allowedOriginPatterns())
        .containsExactly("https://a.example.com", "https://*.b.example.com", "http://c.test");
  }
}
