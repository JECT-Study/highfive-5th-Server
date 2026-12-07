package com.ject.highfive.concert.music;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// Spotify Web API로 곡을 검색한다 (D18). 사용자 로그인 없이 앱 키만 쓰는 Client Credentials 흐름이라
// 리다이렉트 URI·사용자 동의가 필요 없다. 실패하면 모두 CONCERT_013(503)으로 바꿔 던진다
@Slf4j
@Component
public class SpotifyClient {

  private static final String SEARCH_QUERY = "?q={keyword}&type=track&limit={limit}";

  // 개발 모드(2026-02 정책)에서 검색 limit 최대가 10이다. 20을 보내면 400 Invalid limit
  static final int SEARCH_LIMIT = 10;

  // 만료 직전에 쓴 토큰이 요청 중에 만료되지 않도록 조금 일찍 새로 받는다
  private static final Duration TOKEN_REFRESH_MARGIN = Duration.ofSeconds(60);
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
  private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

  private final SpotifyProperties properties;
  private final Clock clock;
  private final RestClient restClient;

  private String accessToken;
  private Instant accessTokenExpiresAt = Instant.MIN;

  @Autowired
  public SpotifyClient(SpotifyProperties properties, Clock clock) {
    this(properties, clock, RestClient.builder().requestFactory(requestFactory()));
  }

  // 테스트에서 가짜 서버(MockRestServiceServer)를 붙인 빌더를 쓰기 위한 생성자
  SpotifyClient(SpotifyProperties properties, Clock clock, RestClient.Builder builder) {
    this.properties = properties;
    this.clock = clock;
    this.restClient = builder.build();
  }

  // 관련도 순서로 최대 SEARCH_LIMIT곡. 결과가 없으면 빈 목록
  public List<SpotifyTrack> searchTracks(String keyword) {
    if (!properties.isConfigured()) {
      log.warn("SPOTIFY_CLIENT_ID·SPOTIFY_CLIENT_SECRET이 비어 있어 곡 검색을 할 수 없습니다.");
      throw new BusinessException(ConcertErrorCode.MUSIC_SEARCH_UNAVAILABLE);
    }
    try {
      return toTracks(searchRetryingOnUnauthorized(keyword));
    } catch (RestClientException e) {
      // 키·토큰은 로그에 남기지 않는다. 예외 메시지에는 요청 헤더가 들어가지 않는다
      log.warn("Spotify 곡 검색 실패: {}", e.getMessage());
      throw new BusinessException(ConcertErrorCode.MUSIC_SEARCH_UNAVAILABLE);
    }
  }

  // 만료 시각 전에 Spotify가 토큰을 거절하면(401) 보관한 토큰을 버리고 새로 받아 한 번만 다시 부른다
  private SearchResponse searchRetryingOnUnauthorized(String keyword) {
    try {
      return search(keyword);
    } catch (HttpClientErrorException.Unauthorized e) {
      discardAccessToken();
      return search(keyword);
    }
  }

  private SearchResponse search(String keyword) {
    return restClient
        .get()
        .uri(properties.searchUrl() + SEARCH_QUERY, keyword, SEARCH_LIMIT)
        .headers(headers -> headers.setBearerAuth(accessToken()))
        .retrieve()
        .body(SearchResponse.class);
  }

  private synchronized void discardAccessToken() {
    accessToken = null;
    accessTokenExpiresAt = Instant.MIN;
  }

  // 토큰은 1시간 유효하다. 메모리에 두고 만료 직전에만 새로 받는다 (동시 요청이 겹쳐도 한 번만 받음)
  private synchronized String accessToken() {
    Instant now = clock.instant();
    if (accessToken != null && now.isBefore(accessTokenExpiresAt.minus(TOKEN_REFRESH_MARGIN))) {
      return accessToken;
    }
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "client_credentials");
    TokenResponse token =
        restClient
            .post()
            .uri(properties.tokenUrl())
            .headers(
                headers -> headers.setBasicAuth(properties.clientId(), properties.clientSecret()))
            .body(form)
            .retrieve()
            .body(TokenResponse.class);
    if (token == null || token.accessToken() == null) {
      throw new RestClientException("Spotify 토큰 응답에 access_token이 없습니다.");
    }
    accessToken = token.accessToken();
    accessTokenExpiresAt = now.plusSeconds(token.expiresIn());
    return accessToken;
  }

  private static List<SpotifyTrack> toTracks(SearchResponse response) {
    if (response == null || response.tracks() == null || response.tracks().items() == null) {
      return List.of();
    }
    // 재생할 수 없는 곡 자리에 null이 올 수 있어 건너뛴다
    return response.tracks().items().stream()
        .filter(Objects::nonNull)
        .map(SpotifyClient::toTrack)
        .toList();
  }

  private static SpotifyTrack toTrack(Item item) {
    String artist =
        item.artists() == null
            ? ""
            : String.join(", ", item.artists().stream().map(Artist::name).toList());
    // images는 큰 것부터 온다. 첫 번째를 쓴다
    String albumImageUrl =
        item.album() == null || item.album().images() == null || item.album().images().isEmpty()
            ? null
            : item.album().images().get(0).url();
    return new SpotifyTrack(
        item.id(),
        item.name(),
        artist,
        (int) Math.round(item.durationMs() / 1000.0),
        albumImageUrl);
  }

  private static SimpleClientHttpRequestFactory requestFactory() {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
    requestFactory.setReadTimeout(READ_TIMEOUT);
    return requestFactory;
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record TokenResponse(
      @JsonProperty("access_token") String accessToken,
      @JsonProperty("expires_in") long expiresIn) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record SearchResponse(Tracks tracks) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record Tracks(List<Item> items) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record Item(
      String id,
      String name,
      @JsonProperty("duration_ms") long durationMs,
      Album album,
      List<Artist> artists) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record Album(List<Image> images) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record Image(String url) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record Artist(String name) {}
}
