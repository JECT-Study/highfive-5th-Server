package com.ject.highfive.concert.music;

import org.springframework.boot.context.properties.ConfigurationProperties;

// 곡 검색용 Spotify 설정. 앱 키는 환경변수(SPOTIFY_CLIENT_ID, SPOTIFY_CLIENT_SECRET)로만 받는다.
// 키가 비어 있어도 서버는 시작하고, 곡 검색을 부를 때 CONCERT_013으로 응답한다.
// tokenUrl(토큰 발급)·searchUrl(곡 검색)은 application.yml에서 정한다
@ConfigurationProperties(prefix = "spotify")
public record SpotifyProperties(
    String clientId, String clientSecret, String tokenUrl, String searchUrl) {

  boolean isConfigured() {
    return clientId != null
        && !clientId.isBlank()
        && clientSecret != null
        && !clientSecret.isBlank();
  }
}
