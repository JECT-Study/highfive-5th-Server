package com.ject.highfive.auth.apple;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

// main의 application.yml이 번들 ID 환경변수를 의도대로 읽는지 확인한다
class AppleOauthPropertiesBindingTest {

  private static AppleOauthProperties bind(Map<String, Object> env) throws IOException {
    StandardEnvironment environment = new StandardEnvironment();
    environment.getPropertySources().addFirst(new MapPropertySource("env", env));
    new YamlPropertySourceLoader()
        .load("main", new FileSystemResource("src/main/resources/application.yml"))
        .forEach(source -> environment.getPropertySources().addLast(source));
    return Binder.get(environment).bind("apple.oauth", AppleOauthProperties.class).get();
  }

  @Test
  @DisplayName("APPLE_CLIENT_IDS에 쉼표로 넣은 번들 ID를 순서대로 읽는다")
  void bindsCommaSeparatedClientIds() throws IOException {
    assertThat(
            bind(Map.of("APPLE_CLIENT_IDS", "com.ject.highfive.dev, com.ject.highfive"))
                .clientIds())
        .containsExactly("com.ject.highfive.dev", "com.ject.highfive");
  }

  @Test
  @DisplayName("예전 이름 APPLE_CLIENT_ID만 있으면 그 값을 쓰고, 둘 다 없으면 비어 있다")
  void fallsBackToOldVariableName() throws IOException {
    assertThat(bind(Map.of("APPLE_CLIENT_ID", "com.ject.highfive.dev")).clientIds())
        .containsExactly("com.ject.highfive.dev");
    assertThat(bind(Map.of()).clientIds()).isEmpty();
  }
}
