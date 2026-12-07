package com.ject.highfive.concert.music;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

// 실제 Spotify 대신 MockRestServiceServer로 토큰 발급·검색 요청과 응답 변환을 확인한다
class SpotifyClientTest {

  private static final String TOKEN_URL = "https://accounts.spotify.com/api/token";
  private static final String SEARCH_URL_PREFIX = "https://api.spotify.com/v1/search?";
  private static final String TOKEN_JSON =
      "{\"access_token\":\"token-1\",\"token_type\":\"Bearer\",\"expires_in\":3600}";
  // 앱 키 "id:secret"의 Base64
  private static final String BASIC_AUTH = "Basic aWQ6c2VjcmV0";

  private static final String SEARCH_JSON =
      """
      {"tracks":{"limit":10,"total":2,"items":[
        {"id":"abc123","name":"Wonderwall","duration_ms":258759,"popularity":80,
         "album":{"name":"Morning Glory","images":[
           {"url":"https://img/640","width":640},{"url":"https://img/300","width":300}]},
         "artists":[{"name":"Oasis","id":"a1"}]},
        {"id":"def456","name":"Collab","duration_ms":200400,
         "album":{"images":[]},
         "artists":[{"name":"A"},{"name":"B"}]}
      ]}}
      """;

  private MockRestServiceServer server;
  private MutableClock clock;
  private SpotifyClient client;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    clock = new MutableClock(Instant.parse("2026-12-07T00:00:00Z"));
    client = new SpotifyClient(properties("id", "secret"), clock, builder);
  }

  @Test
  @DisplayName("앱 키로 토큰을 받아 곡을 검색하고, 제목·아티스트·길이(초)·앨범 이미지로 바꾼다")
  void searchTracks() {
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", BASIC_AUTH))
        .andExpect(content().string("grant_type=client_credentials"))
        .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=oasis&type=track&limit=10"))
        .andExpect(header("Authorization", "Bearer token-1"))
        .andRespond(withSuccess(SEARCH_JSON, MediaType.APPLICATION_JSON));

    List<SpotifyTrack> tracks = client.searchTracks("oasis");

    assertThat(tracks)
        .containsExactly(
            new SpotifyTrack("abc123", "Wonderwall", "Oasis", 259, "https://img/640"),
            new SpotifyTrack("def456", "Collab", "A, B", 200, null));
    server.verify();
  }

  @Test
  @DisplayName("한글·공백이 든 검색어는 인코딩해서 보낸다")
  void searchTracksEncodesKeyword() {
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    server
        .expect(
            once(),
            requestTo(
                SEARCH_URL_PREFIX
                    + "q=%ED%95%9C%EC%88%A8%20%EB%85%B8%EB%9E%98&type=track&limit=10"))
        .andRespond(withSuccess("{\"tracks\":{\"items\":[]}}", MediaType.APPLICATION_JSON));

    assertThat(client.searchTracks("한숨 노래")).isEmpty();
    server.verify();
  }

  @Test
  @DisplayName("결과가 없으면 빈 목록이다")
  void searchTracksEmpty() {
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=zzzz&type=track&limit=10"))
        .andRespond(withSuccess("{\"tracks\":{\"items\":[]}}", MediaType.APPLICATION_JSON));

    assertThat(client.searchTracks("zzzz")).isEmpty();
  }

  @Test
  @DisplayName("결과 목록에 null 항목이 섞여 있으면 건너뛴다")
  void searchTracksSkipsNullItems() {
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=oasis&type=track&limit=10"))
        .andRespond(
            withSuccess(
                "{\"tracks\":{\"items\":[null,{\"id\":\"abc123\",\"name\":\"Wonderwall\","
                    + "\"duration_ms\":258759,\"artists\":[{\"name\":\"Oasis\"}]}]}}",
                MediaType.APPLICATION_JSON));

    assertThat(client.searchTracks("oasis"))
        .containsExactly(new SpotifyTrack("abc123", "Wonderwall", "Oasis", 259, null));
  }

  @Test
  @DisplayName("토큰은 만료 전까지 다시 쓰고, 만료 1분 전부터 새로 받는다")
  void reusesTokenUntilExpiry() {
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=a&type=track&limit=10"))
        .andExpect(header("Authorization", "Bearer token-1"))
        .andRespond(withSuccess("{\"tracks\":{\"items\":[]}}", MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=b&type=track&limit=10"))
        .andExpect(header("Authorization", "Bearer token-1"))
        .andRespond(withSuccess("{\"tracks\":{\"items\":[]}}", MediaType.APPLICATION_JSON));

    client.searchTracks("a");
    // 3600초 중 3500초 지남: 아직 쓸 수 있다
    clock.advanceSeconds(3500);
    client.searchTracks("b");
    server.verify();

    server.reset();
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(
            withSuccess(
                "{\"access_token\":\"token-2\",\"expires_in\":3600}", MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=c&type=track&limit=10"))
        .andExpect(header("Authorization", "Bearer token-2"))
        .andRespond(withSuccess("{\"tracks\":{\"items\":[]}}", MediaType.APPLICATION_JSON));

    // 3541초 지남 = 만료까지 59초: 새로 받는다
    clock.advanceSeconds(41);
    client.searchTracks("c");
    server.verify();
  }

  @Test
  @DisplayName("Spotify가 오류를 주면 CONCERT_013이다")
  void searchFailsWhenSpotifyErrors() {
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=oasis&type=track&limit=10"))
        .andRespond(withServerError());

    assertUnavailable("oasis");
  }

  @Test
  @DisplayName("만료 전에 검색이 401이면 토큰을 버리고 새로 받아 한 번 다시 검색한다")
  void retriesOnceWithNewTokenWhenUnauthorized() {
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=oasis&type=track&limit=10"))
        .andExpect(header("Authorization", "Bearer token-1"))
        .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(
            withSuccess(
                "{\"access_token\":\"token-2\",\"expires_in\":3600}", MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=oasis&type=track&limit=10"))
        .andExpect(header("Authorization", "Bearer token-2"))
        .andRespond(withSuccess(SEARCH_JSON, MediaType.APPLICATION_JSON));

    assertThat(client.searchTracks("oasis")).hasSize(2);
    server.verify();
  }

  @Test
  @DisplayName("다시 검색해도 401이면 더 시도하지 않고 CONCERT_013이다")
  void failsWhenStillUnauthorizedAfterRetry() {
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=oasis&type=track&limit=10"))
        .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(
            withSuccess(
                "{\"access_token\":\"token-2\",\"expires_in\":3600}", MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(SEARCH_URL_PREFIX + "q=oasis&type=track&limit=10"))
        .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

    assertUnavailable("oasis");
    server.verify();
  }

  @Test
  @DisplayName("토큰 발급이 거절되면(앱 키 오류·Premium 만료) CONCERT_013이다")
  void searchFailsWhenTokenDenied() {
    server
        .expect(once(), requestTo(TOKEN_URL))
        .andRespond(
            withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"invalid_client\"}"));

    assertUnavailable("oasis");
  }

  @Test
  @DisplayName("앱 키가 비어 있으면 Spotify를 부르지 않고 CONCERT_013이다")
  void searchFailsWhenNotConfigured() {
    RestClient.Builder builder = RestClient.builder();
    // 기대하는 요청이 하나도 없는 서버. 요청이 나가면 AssertionError로 테스트가 실패한다
    MockRestServiceServer.bindTo(builder).build();
    SpotifyClient unconfigured = new SpotifyClient(properties("", ""), clock, builder);

    assertThatThrownBy(() -> unconfigured.searchTracks("oasis"))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.MUSIC_SEARCH_UNAVAILABLE));
  }

  private static SpotifyProperties properties(String clientId, String clientSecret) {
    return new SpotifyProperties(
        clientId, clientSecret, TOKEN_URL, "https://api.spotify.com/v1/search");
  }

  private void assertUnavailable(String keyword) {
    assertThatThrownBy(() -> client.searchTracks(keyword))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.MUSIC_SEARCH_UNAVAILABLE));
  }

  // 토큰 만료 시각 계산을 확인하려고 시각을 앞당길 수 있게 만든 시계
  private static final class MutableClock extends Clock {

    private Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    void advanceSeconds(long seconds) {
      now = now.plusSeconds(seconds);
    }

    @Override
    public ZoneId getZone() {
      return ZoneId.of("Asia/Seoul");
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
