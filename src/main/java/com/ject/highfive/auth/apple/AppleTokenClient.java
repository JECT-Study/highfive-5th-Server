package com.ject.highfive.auth.apple;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

// 애플 Sign in with Apple 서버 API 클라이언트 (JECT-301).
// - 로그인 시 인가 코드(authorizationCode)를 refresh token으로 교환한다 (/auth/token)
// - 탈퇴 시 저장한 refresh token으로 애플 토큰을 폐기한다 (/auth/revoke)
// 키 설정이 비어 있으면 건너뛰고, 애플 서버 호출이 실패해도 로그인·탈퇴 자체는 막지 않는다
@Slf4j
@Component
public class AppleTokenClient {

  private static final String APPLE_AUDIENCE = "https://appleid.apple.com";
  private static final Duration CLIENT_SECRET_EXPIRY = Duration.ofMinutes(5);
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
  private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

  private final AppleOauthProperties properties;
  private final Clock clock;
  private final RestClient restClient;
  private final ECPrivateKey privateKey;

  @Autowired
  public AppleTokenClient(AppleOauthProperties properties, Clock clock) {
    this(properties, clock, RestClient.builder().requestFactory(requestFactory()));
  }

  // 테스트에서 가짜 서버(MockRestServiceServer)를 붙인 빌더를 쓰기 위한 생성자
  AppleTokenClient(AppleOauthProperties properties, Clock clock, RestClient.Builder builder) {
    this.properties = properties;
    this.clock = clock;
    this.restClient = builder.build();
    this.privateKey = initializePrivateKey(properties);
  }

  public boolean isEnabled() {
    return privateKey != null;
  }

  // 로그인 시 받은 인가 코드로 애플 refresh token을 받아 온다. 실패하면 빈 값(로그인은 계속 진행).
  // 인가 코드는 발급받은 앱의 번들 ID로만 교환되므로, 같은 로그인의 ID 토큰 aud를 client_id로 쓴다
  public Optional<AppleRefreshToken> exchangeRefreshToken(
      String authorizationCode, List<String> idTokenAudiences) {
    if (!isEnabled() || authorizationCode == null || authorizationCode.isBlank()) {
      return Optional.empty();
    }
    Optional<String> allowedClientId =
        idTokenAudiences.stream().filter(properties.clientIds()::contains).findFirst();
    if (allowedClientId.isEmpty()) {
      log.warn("APPLE_CLIENT_IDS에 없는 번들 ID라 애플 토큰 교환을 건너뜁니다: {}", idTokenAudiences);
      return Optional.empty();
    }
    String clientId = allowedClientId.get();
    try {
      MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
      form.add("client_id", clientId);
      form.add("client_secret", createClientSecret(clientId));
      form.add("code", authorizationCode.strip());
      form.add("grant_type", "authorization_code");

      TokenResponse response =
          restClient
              .post()
              .uri(properties.tokenUrlOrDefault())
              .contentType(MediaType.APPLICATION_FORM_URLENCODED)
              .body(form)
              .retrieve()
              .body(TokenResponse.class);
      if (response == null
          || response.refreshToken() == null
          || response.refreshToken().isBlank()) {
        log.warn("애플 토큰 교환 응답에 refresh_token이 없습니다.");
        return Optional.empty();
      }
      return Optional.of(new AppleRefreshToken(response.refreshToken(), clientId));
    } catch (RuntimeException e) {
      log.warn("애플 refresh token 교환에 실패했습니다 (client_id={}): {}", clientId, e.getMessage());
      return Optional.empty();
    }
  }

  // 탈퇴 커밋 뒤 저장해 둔 애플 refresh token을 폐기한다. 실패해도 로그만 남긴다.
  // issuedClientId: 토큰을 발급받은 번들 ID. 저장하기 전의 토큰(null)은 첫 번째 번들 ID로 폐기한다
  public void revokeRefreshToken(String refreshToken, String issuedClientId) {
    if (!isEnabled() || refreshToken == null || refreshToken.isBlank()) {
      return;
    }
    String clientId =
        issuedClientId == null || issuedClientId.isBlank()
            ? properties.clientIds().get(0)
            : issuedClientId;
    try {
      MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
      form.add("client_id", clientId);
      form.add("client_secret", createClientSecret(clientId));
      form.add("token", refreshToken);
      form.add("token_type_hint", "refresh_token");

      restClient
          .post()
          .uri(properties.revokeUrlOrDefault())
          .contentType(MediaType.APPLICATION_FORM_URLENCODED)
          .body(form)
          .retrieve()
          .toBodilessEntity();
    } catch (RuntimeException e) {
      log.warn("애플 토큰 폐기(revoke)에 실패했습니다 (client_id={}): {}", clientId, e.getMessage());
    }
  }

  // Apple .p8 키(EC P-256)로 ES256 client_secret JWT를 서명한다
  String createClientSecret(String clientId) {
    Instant now = clock.instant();
    JWSHeader header =
        new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(properties.keyId().strip()).build();
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .issuer(properties.teamId().strip())
            .issueTime(Date.from(now))
            .expirationTime(Date.from(now.plus(CLIENT_SECRET_EXPIRY)))
            .audience(APPLE_AUDIENCE)
            .subject(clientId)
            .build();
    try {
      SignedJWT jwt = new SignedJWT(header, claims);
      jwt.sign(new ECDSASigner(privateKey));
      return jwt.serialize();
    } catch (JOSEException e) {
      throw new IllegalStateException("애플 client_secret JWT 서명에 실패했습니다.", e);
    }
  }

  private static ECPrivateKey initializePrivateKey(AppleOauthProperties properties) {
    if (!properties.hasApiCredentials()) {
      if (properties.hasAnyApiCredential()) {
        log.warn(
            "애플 OAuth 설정(APPLE_CLIENT_IDS·APPLE_TEAM_ID·APPLE_KEY_ID·APPLE_PRIVATE_KEY_BASE64)이"
                + " 일부 비어 있어 애플 토큰 교환·폐기를 비활성화합니다.");
      }
      return null;
    }
    if (!properties.hasEncryptionKey()) {
      // 애플 OAuth 키를 모두 넣었는데 암호화 키가 없으면 평문 저장·무시 방지를 위해 기동을 멈춘다
      throw new IllegalStateException(
          "애플 OAuth 키를 설정했으면 apple.oauth.token-encryption-key(APPLE_TOKEN_ENCRYPTION_KEY)도"
              + " 필요합니다.");
    }
    return parseEcPrivateKey(properties.privateKeyBase64());
  }

  // PEM 파일 전체를 Base64로 인코딩한 값과 PKCS#8 DER 바이트를 Base64로 인코딩한 값 모두 허용한다
  private static ECPrivateKey parseEcPrivateKey(String base64Value) {
    try {
      // base64 명령 기본 출력처럼 줄바꿈이 섞여도 읽는다
      byte[] decoded = Base64.getMimeDecoder().decode(base64Value);
      String asText = new String(decoded, StandardCharsets.UTF_8);
      byte[] pkcs8Bytes =
          asText.contains("BEGIN PRIVATE KEY") ? stripPemHeaderAndDecode(asText) : decoded;
      PrivateKey key =
          KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(pkcs8Bytes));
      if (!(key instanceof ECPrivateKey ecPrivateKey)) {
        throw new IllegalStateException("APPLE_PRIVATE_KEY_BASE64는 EC(.p8) 개인키여야 합니다.");
      }
      // P-384 등 비 P-256 키가 첫 서명 시점이 아닌 기동 시점에 바로 실패하도록 ES256 호환성을 확인한다
      ECDSASigner signer = new ECDSASigner(ecPrivateKey);
      if (!signer.supportedJWSAlgorithms().contains(JWSAlgorithm.ES256)) {
        throw new IllegalStateException("APPLE_PRIVATE_KEY_BASE64는 P-256(ES256) EC 개인키여야 합니다.");
      }
      return ecPrivateKey;
    } catch (GeneralSecurityException | JOSEException | IllegalArgumentException e) {
      throw new IllegalStateException("APPLE_PRIVATE_KEY_BASE64를 EC 개인키로 읽을 수 없습니다.", e);
    }
  }

  private static byte[] stripPemHeaderAndDecode(String pem) {
    String stripped =
        pem.replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "")
            .replaceAll("\\s+", "");
    return Base64.getDecoder().decode(stripped);
  }

  private static SimpleClientHttpRequestFactory requestFactory() {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
    requestFactory.setReadTimeout(READ_TIMEOUT);
    return requestFactory;
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record TokenResponse(@JsonProperty("refresh_token") String refreshToken) {}
}
