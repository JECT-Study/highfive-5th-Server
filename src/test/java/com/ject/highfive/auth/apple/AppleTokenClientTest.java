package com.ject.highfive.auth.apple;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

class AppleTokenClientTest {

  private static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-06-01T12:00:00Z"), ZoneOffset.UTC);
  private static final String ENCRYPTION_KEY =
      Base64.getEncoder()
          .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

  private static final String DEV_APP = "com.ject.highfive.dev";
  private static final String RELEASE_APP = "com.ject.highfive";

  private static KeyPair ecKeyPair;
  private static String pemBase64;
  private static String wrappedPemBase64;
  private static String derBase64;

  @BeforeAll
  static void generateKeyPair() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
    generator.initialize(new ECGenParameterSpec("secp256r1"));
    ecKeyPair = generator.generateKeyPair();
    byte[] pkcs8 = ecKeyPair.getPrivate().getEncoded();
    derBase64 = Base64.getEncoder().encodeToString(pkcs8);
    String pem =
        "-----BEGIN PRIVATE KEY-----\n"
            + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8)).encodeToString(pkcs8)
            + "\n-----END PRIVATE KEY-----\n";
    byte[] pemBytes = pem.getBytes(StandardCharsets.UTF_8);
    pemBase64 = Base64.getEncoder().encodeToString(pemBytes);
    wrappedPemBase64 =
        Base64.getMimeEncoder(76, "\n".getBytes(StandardCharsets.UTF_8)).encodeToString(pemBytes);
  }

  private static AppleOauthProperties enabledProperties(String privateKeyBase64) {
    return new AppleOauthProperties(
        List.of(DEV_APP, RELEASE_APP),
        "TEAM123456",
        "KEY1234567",
        privateKeyBase64,
        ENCRYPTION_KEY,
        null,
        null);
  }

  @Test
  @DisplayName("PEM Base64·줄바꿈 포함 Base64·DER Base64 개인키 모두 ES256 client_secret JWT를 정상 서명한다")
  void createClientSecretSignsValidEs256JwtForPemAndDer() throws Exception {
    for (String key : new String[] {pemBase64, wrappedPemBase64, derBase64}) {
      AppleTokenClient client =
          new AppleTokenClient(enabledProperties(key), FIXED_CLOCK, RestClient.builder());

      assertThat(client.isEnabled()).isTrue();
      SignedJWT jwt = SignedJWT.parse(client.createClientSecret(RELEASE_APP));

      assertThat(jwt.verify(new ECDSAVerifier((ECPublicKey) ecKeyPair.getPublic()))).isTrue();
      assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.ES256);
      assertThat(jwt.getHeader().getKeyID()).isEqualTo("KEY1234567");
      assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("TEAM123456");
      assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo(RELEASE_APP);
      assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("https://appleid.apple.com");
      assertThat(jwt.getJWTClaimsSet().getIssueTime()).isEqualTo(Date.from(FIXED_CLOCK.instant()));
      assertThat(jwt.getJWTClaimsSet().getExpirationTime())
          .isEqualTo(Date.from(FIXED_CLOCK.instant().plusSeconds(300)));
    }
  }

  @Test
  @DisplayName("인가 코드 교환에 성공하면 refresh_token을 돌려준다")
  void exchangeRefreshTokenSucceeds() {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    AppleTokenClient client =
        new AppleTokenClient(enabledProperties(pemBase64), FIXED_CLOCK, builder);

    server
        .expect(requestTo("https://appleid.apple.com/auth/token"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
        .andExpect(
            request -> {
              String body = request.getBody().toString();
              assertThat(body).contains("client_id=com.ject.highfive.dev&");
              assertThat(body).contains("code=auth-code-123");
              assertThat(body).contains("grant_type=authorization_code");
              assertThat(body).contains("client_secret=");
            })
        .andRespond(
            withSuccess(
                "{\"access_token\":\"at\",\"refresh_token\":\"rt-apple-001\",\"expires_in\":3600}",
                MediaType.APPLICATION_JSON));

    assertThat(client.exchangeRefreshToken("auth-code-123", List.of(DEV_APP)))
        .contains(new AppleRefreshToken("rt-apple-001", DEV_APP));
    server.verify();
  }

  @Test
  @DisplayName("토큰 교환 응답에 refresh_token이 없거나 400 오류가 나면 예외 없이 빈 값을 돌려준다")
  void exchangeRefreshTokenReturnsEmptyOnMissingTokenOrError() {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    AppleTokenClient client =
        new AppleTokenClient(enabledProperties(pemBase64), FIXED_CLOCK, builder);

    server
        .expect(requestTo("https://appleid.apple.com/auth/token"))
        .andRespond(withSuccess("{\"access_token\":\"at\"}", MediaType.APPLICATION_JSON));
    server
        .expect(requestTo("https://appleid.apple.com/auth/token"))
        .andRespond(withBadRequest().body("{\"error\":\"invalid_grant\"}"));

    assertThat(client.exchangeRefreshToken("code-1", List.of(DEV_APP))).isEmpty();
    assertThat(client.exchangeRefreshToken("code-2", List.of(DEV_APP))).isEmpty();
    server.verify();
  }

  @Test
  @DisplayName("토큰 폐기 요청은 /auth/revoke로 refresh_token 힌트를 보내고, 실패해도 예외를 전파하지 않는다")
  void revokeRefreshTokenPostsAndSwallowsErrors() {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    AppleTokenClient client =
        new AppleTokenClient(enabledProperties(pemBase64), FIXED_CLOCK, builder);

    server
        .expect(requestTo("https://appleid.apple.com/auth/revoke"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
        .andExpect(
            request -> {
              String body = request.getBody().toString();
              assertThat(body).contains("client_id=com.ject.highfive.dev&");
              assertThat(body).contains("token=rt-apple-001");
              assertThat(body).contains("token_type_hint=refresh_token");
              assertThat(body).contains("client_secret=");
            })
        .andRespond(withSuccess());
    server.expect(requestTo("https://appleid.apple.com/auth/revoke")).andRespond(withServerError());

    assertThatCode(() -> client.revokeRefreshToken("rt-apple-001", DEV_APP))
        .doesNotThrowAnyException();
    assertThatCode(() -> client.revokeRefreshToken("rt-apple-002", DEV_APP))
        .doesNotThrowAnyException();
    server.verify();
  }

  @Test
  @DisplayName("애플 OAuth 설정이 비어 있거나 일부만 있으면 비활성화되고 외부 호출을 하지 않는다")
  void blankOrPartialCredentialsDisableClient() {
    RestClient.Builder builder = RestClient.builder();
    final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    AppleTokenClient emptyClient =
        new AppleTokenClient(
            new AppleOauthProperties(null, null, null, null, null, null, null),
            FIXED_CLOCK,
            builder);
    AppleTokenClient partialClient =
        new AppleTokenClient(
            new AppleOauthProperties(List.of(DEV_APP), null, null, null, null, null, null),
            FIXED_CLOCK,
            builder);

    assertThat(emptyClient.isEnabled()).isFalse();
    assertThat(partialClient.isEnabled()).isFalse();
    assertThat(emptyClient.exchangeRefreshToken("code", List.of(DEV_APP))).isEmpty();
    assertThatCode(() -> emptyClient.revokeRefreshToken("rt", DEV_APP)).doesNotThrowAnyException();
    server.verify();
  }

  @Test
  @DisplayName("애플 API 키를 모두 넣었는데 암호화 키가 없거나 개인키 형식·곡선이 잘못되면 기동 시 예외를 던진다")
  void missingEncryptionKeyOrInvalidPrivateKeyFailsFast() throws Exception {
    AppleOauthProperties noEncKey =
        new AppleOauthProperties(
            List.of(DEV_APP), "TEAM123456", "KEY1234567", pemBase64, "", null, null);
    assertThatThrownBy(() -> new AppleTokenClient(noEncKey, FIXED_CLOCK, RestClient.builder()))
        .isInstanceOf(IllegalStateException.class);

    AppleOauthProperties badKey = enabledProperties("not-a-valid-key!!!");
    assertThatThrownBy(() -> new AppleTokenClient(badKey, FIXED_CLOCK, RestClient.builder()))
        .isInstanceOf(IllegalStateException.class);

    KeyPairGenerator p384Generator = KeyPairGenerator.getInstance("EC");
    p384Generator.initialize(new ECGenParameterSpec("secp384r1"));
    String p384DerBase64 =
        Base64.getEncoder()
            .encodeToString(p384Generator.generateKeyPair().getPrivate().getEncoded());
    AppleOauthProperties p384Key = enabledProperties(p384DerBase64);
    assertThatThrownBy(() -> new AppleTokenClient(p384Key, FIXED_CLOCK, RestClient.builder()))
        .isInstanceOf(IllegalStateException.class);
  }

  // 요청 본문의 client_id와 client_secret의 sub가 모두 기대한 번들 ID인지 확인한다
  private static RequestMatcher sentWithClientId(String clientId) {
    return request -> {
      Map<String, String> form =
          UriComponentsBuilder.fromUriString(
                  "?" + ((MockClientHttpRequest) request).getBodyAsString())
              .build()
              .getQueryParams()
              .toSingleValueMap();
      assertThat(form).containsEntry("client_id", clientId);
      try {
        assertThat(SignedJWT.parse(form.get("client_secret")).getJWTClaimsSet().getSubject())
            .isEqualTo(clientId);
      } catch (ParseException e) {
        throw new AssertionError(e);
      }
    };
  }

  @Test
  @DisplayName("번들 ID마다 ID 토큰 aud와 같은 client_id로 교환하고, 발급 때의 client_id로 폐기한다")
  void exchangesAndRevokesWithIssuedClientId() {
    RestClient.Builder builder = RestClient.builder();
    final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    AppleTokenClient client =
        new AppleTokenClient(enabledProperties(pemBase64), FIXED_CLOCK, builder);
    for (String app : List.of(DEV_APP, RELEASE_APP)) {
      server
          .expect(requestTo("https://appleid.apple.com/auth/token"))
          .andExpect(sentWithClientId(app))
          .andRespond(withSuccess("{\"refresh_token\":\"rt\"}", MediaType.APPLICATION_JSON));
      server
          .expect(requestTo("https://appleid.apple.com/auth/revoke"))
          .andExpect(sentWithClientId(app))
          .andRespond(withSuccess());
    }

    for (String app : List.of(DEV_APP, RELEASE_APP)) {
      AppleRefreshToken issued = client.exchangeRefreshToken("code", List.of(app)).orElseThrow();
      assertThat(issued).isEqualTo(new AppleRefreshToken("rt", app));
      client.revokeRefreshToken(issued.value(), issued.clientId());
    }
    server.verify();
  }

  @Test
  @DisplayName("허용 목록에 없는 aud면 애플을 호출하지 않고 빈 값을 돌려준다")
  void audienceOutsideAllowedListSkipsExchange() {
    RestClient.Builder builder = RestClient.builder();
    final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    AppleTokenClient client =
        new AppleTokenClient(enabledProperties(pemBase64), FIXED_CLOCK, builder);

    assertThat(client.exchangeRefreshToken("code", List.of("com.other.app"))).isEmpty();
    assertThat(client.exchangeRefreshToken("code", List.of())).isEmpty();
    server.verify();
  }

  @Test
  @DisplayName("저장된 번들 ID가 허용 목록에서 빠졌어도 발급 때의 client_id로 폐기한다")
  void tokenIssuedByRemovedClientIdIsRevokedWithItsOwnClientId() {
    RestClient.Builder builder = RestClient.builder();
    final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    server
        .expect(requestTo("https://appleid.apple.com/auth/revoke"))
        .andExpect(sentWithClientId("com.ject.highfive.old"))
        .andRespond(withSuccess());

    new AppleTokenClient(enabledProperties(pemBase64), FIXED_CLOCK, builder)
        .revokeRefreshToken("rt", "com.ject.highfive.old");
    server.verify();
  }

  @Test
  @DisplayName("번들 ID가 저장되지 않은 예전 토큰은 첫 번째 번들 ID로 폐기한다")
  void tokenWithoutClientIdIsRevokedWithFirstClientId() {
    RestClient.Builder builder = RestClient.builder();
    final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    server
        .expect(requestTo("https://appleid.apple.com/auth/revoke"))
        .andExpect(sentWithClientId(DEV_APP))
        .andRespond(withSuccess());

    new AppleTokenClient(enabledProperties(pemBase64), FIXED_CLOCK, builder)
        .revokeRefreshToken("rt-old", null);
    server.verify();
  }
}
