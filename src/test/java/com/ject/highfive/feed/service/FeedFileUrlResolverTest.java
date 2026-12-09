package com.ject.highfive.feed.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FeedFileUrlResolverTest {

  @Test
  @DisplayName("기준 주소 뒤에 fileKey를 붙인다")
  void joinsBaseAndKey() {
    assertThat(new FeedFileUrlResolver("https://cdn.example.com/dev").resolve("feed/a.jpg"))
        .isEqualTo("https://cdn.example.com/dev/feed/a.jpg");
  }

  @Test
  @DisplayName("기준 주소 끝의 슬래시는 한 번만 쓴다")
  void trimsTrailingSlash() {
    assertThat(new FeedFileUrlResolver("https://cdn.example.com/dev/").resolve("feed/a.jpg"))
        .isEqualTo("https://cdn.example.com/dev/feed/a.jpg");
  }

  @Test
  @DisplayName("업로드 설정과 같이 앞뒤 공백과 끝의 슬래시 여러 개를 모두 뗀다")
  void trimsSpacesAndAllTrailingSlashes() {
    assertThat(
            new FeedFileUrlResolver(" https://cdn.example.com// ")
                .resolve("dev/feeds/images/1/a.jpg"))
        .isEqualTo("https://cdn.example.com/dev/feeds/images/1/a.jpg");
  }

  @Test
  @DisplayName("기준 주소가 비어 있으면 /fileKey가 나간다")
  void blankBase() {
    assertThat(new FeedFileUrlResolver("").resolve("feed/a.jpg")).isEqualTo("/feed/a.jpg");
  }
}
