package com.ject.highfive.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.auth.dto.TokenResponse;
import com.ject.highfive.auth.repository.RefreshTokenRepository;
import com.ject.highfive.auth.repository.RefreshTokenRepository.RotateResult;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.UserRestrictedException;
import com.ject.highfive.global.exception.UserRestrictionInfo;
import com.ject.highfive.global.security.LoginCheckResult;
import com.ject.highfive.global.security.LoginUserChecker;
import com.ject.highfive.global.security.jwt.JwtProperties;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.global.security.jwt.RefreshTokenClaims;
import com.ject.highfive.global.security.jwt.TokenType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class AuthServiceTest {

  private static final Duration REFRESH_EXPIRY = Duration.ofDays(14);
  private static final byte[] SECRET = "test-secret-key-that-is-at-least-32-bytes!!".getBytes();
  private static final JwtProperties PROPERTIES =
      new JwtProperties(
          Base64.getEncoder().encodeToString(SECRET), Duration.ofMinutes(30), REFRESH_EXPIRY);

  private final JwtTokenProvider jwtTokenProvider =
      new JwtTokenProvider(PROPERTIES, Clock.systemUTC());
  private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
  private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
  private final LoginUserChecker loginUserChecker = mock(LoginUserChecker.class);
  private final AuthService authService =
      new AuthService(
          jwtTokenProvider, PROPERTIES, refreshTokenRepository, eventPublisher, loginUserChecker);

  AuthServiceTest() {
    given(loginUserChecker.check(any())).willReturn(LoginCheckResult.allowed());
  }

  private static void assertRefreshRejected(Runnable action, AuthErrorCode expected) {
    assertThatThrownBy(action::run)
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(expected);
  }

  private void rotateReturns(RotateResult result) {
    given(refreshTokenRepository.rotate(any(), any(), any(), any(), any())).willReturn(result);
  }

  @Test
  @DisplayName("로그인하면 새 세션 ID로 토큰을 발급하고 리프레시 토큰을 14일 동안 저장한다")
  void issueTokensSavesRefreshToken() {
    TokenResponse tokens = authService.issueTokens(7L);

    RefreshTokenClaims claims = jwtTokenProvider.parseRefresh(tokens.refreshToken());
    assertThat(jwtTokenProvider.parse(tokens.accessToken(), TokenType.ACCESS)).isEqualTo(7L);
    assertThat(claims.userId()).isEqualTo(7L);
    assertThat(claims.sessionId()).isNotBlank();
    verify(refreshTokenRepository)
        .save(7L, claims.sessionId(), tokens.refreshToken(), REFRESH_EXPIRY);
    assertThat(
            jwtTokenProvider.parseRefresh(authService.issueTokens(7L).refreshToken()).sessionId())
        .isNotEqualTo(claims.sessionId());
  }

  @Test
  @DisplayName("재발급하면 같은 세션 ID로 새 토큰을 만들어 저장된 토큰을 바꾼다")
  void refreshRotatesTokenKeepingSession() {
    String refreshToken = jwtTokenProvider.createRefreshToken(7L, "session-a");
    given(
            refreshTokenRepository.rotate(
                eq(7L), eq("session-a"), eq(refreshToken), anyString(), eq(REFRESH_EXPIRY)))
        .willReturn(RotateResult.ROTATED);

    TokenResponse tokens = authService.refresh(refreshToken);

    assertThat(tokens.refreshToken()).isNotEqualTo(refreshToken);
    assertThat(jwtTokenProvider.parseRefresh(tokens.refreshToken()).sessionId())
        .isEqualTo("session-a");
    assertThat(jwtTokenProvider.parse(tokens.accessToken(), TokenType.ACCESS)).isEqualTo(7L);
    verify(refreshTokenRepository)
        .rotate(7L, "session-a", refreshToken, tokens.refreshToken(), REFRESH_EXPIRY);
  }

  @Test
  @DisplayName("다른 기기에서 로그인해 세션이 바뀌었으면 AUTH_008")
  void refreshAfterLoginElsewhereIsAuth008() {
    rotateReturns(RotateResult.OTHER_SESSION);

    assertRefreshRejected(
        () -> authService.refresh(jwtTokenProvider.createRefreshToken(7L)),
        AuthErrorCode.LOGGED_IN_ELSEWHERE);
  }

  @Test
  @DisplayName("같은 세션의 이미 쓴 토큰, 로그아웃해 저장값이 없으면 AUTH_004")
  void staleOrMissingTokenIsAuth004() {
    rotateReturns(RotateResult.STALE_TOKEN);
    assertRefreshRejected(
        () -> authService.refresh(jwtTokenProvider.createRefreshToken(7L)),
        AuthErrorCode.REFRESH_TOKEN_INVALID);

    rotateReturns(RotateResult.NOT_FOUND);
    assertRefreshRejected(
        () -> authService.refresh(jwtTokenProvider.createRefreshToken(7L)),
        AuthErrorCode.REFRESH_TOKEN_INVALID);
  }

  @Test
  @DisplayName("잘못됐거나 만료됐거나 액세스 토큰·세션 ID 없는 예전 토큰을 보내면 저장소를 보지 않고 AUTH_004")
  void refreshWithInvalidTokenIsRejected() {
    String expired =
        new JwtTokenProvider(
                PROPERTIES, Clock.fixed(Instant.now().minus(Duration.ofDays(15)), ZoneOffset.UTC))
            .createRefreshToken(7L);

    assertRefreshRejected(
        () -> authService.refresh("not-a-jwt"), AuthErrorCode.REFRESH_TOKEN_INVALID);
    assertRefreshRejected(() -> authService.refresh(expired), AuthErrorCode.REFRESH_TOKEN_INVALID);
    assertRefreshRejected(
        () -> authService.refresh(jwtTokenProvider.createAccessToken(7L)),
        AuthErrorCode.REFRESH_TOKEN_INVALID);
    assertRefreshRejected(
        () -> authService.refresh(legacyRefreshTokenWithoutSession()),
        AuthErrorCode.REFRESH_TOKEN_INVALID);
    assertRefreshRejected(
        () -> authService.refresh(refreshTokenWithSession("   ")),
        AuthErrorCode.REFRESH_TOKEN_INVALID);
    verify(refreshTokenRepository, never()).rotate(any(), any(), any(), any(), any());
  }

  // 세션 ID(sid)를 넣기 전에 발급한 리프레시 토큰
  private static String legacyRefreshTokenWithoutSession() {
    return refreshTokenWithSession(null);
  }

  // 서명은 맞지만 세션 ID를 마음대로 넣은 리프레시 토큰 (null이면 sid 없음)
  private static String refreshTokenWithSession(String sessionId) {
    Instant now = Instant.now();
    JwtClaimsSet.Builder builder =
        JwtClaimsSet.builder()
            .subject("7")
            .claim("type", TokenType.REFRESH.name())
            .issuedAt(now)
            .expiresAt(now.plus(REFRESH_EXPIRY));
    if (sessionId != null) {
      builder.claim("sid", sessionId);
    }
    JwtClaimsSet claims = builder.build();
    return NimbusJwtEncoder.withSecretKey(new SecretKeySpec(SECRET, "HmacSHA256"))
        .build()
        .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
        .getTokenValue();
  }

  @Test
  @DisplayName("탈퇴·미존재 회원이 재발급을 시도하면 리프레시 토큰을 지우고 AUTH_004, 이용 제한 회원은 AUTH_010")
  void refreshBlocksUnavailableAndRestrictedUsers() {
    given(loginUserChecker.check(7L)).willReturn(LoginCheckResult.unavailable());
    assertRefreshRejected(
        () -> authService.refresh(jwtTokenProvider.createRefreshToken(7L)),
        AuthErrorCode.REFRESH_TOKEN_INVALID);
    verify(refreshTokenRepository).deleteByUserId(7L);

    UserRestrictionInfo info = UserRestrictionInfo.of("정책 위반", null);
    given(loginUserChecker.check(8L)).willReturn(LoginCheckResult.restricted(info));
    assertThatThrownBy(() -> authService.refresh(jwtTokenProvider.createRefreshToken(8L)))
        .isInstanceOf(UserRestrictedException.class)
        .satisfies(
            e -> {
              UserRestrictedException restricted = (UserRestrictedException) e;
              assertThat(restricted.getErrorCode()).isEqualTo(AuthErrorCode.USER_RESTRICTED);
              assertThat(restricted.getRestrictionInfo()).isEqualTo(info);
            });
    verify(refreshTokenRepository).deleteByUserId(8L);
    verify(refreshTokenRepository, never()).rotate(any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("로그아웃하면 저장된 리프레시 토큰을 지우고 기기 토큰 삭제를 알린다")
  void logoutDeletesRefreshToken() {
    authService.logout(7L);

    verify(refreshTokenRepository).deleteByUserId(7L);
    verify(eventPublisher).publishEvent(new UserLoggedOutEvent(7L));
  }
}
