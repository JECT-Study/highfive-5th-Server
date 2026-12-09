package com.ject.highfive.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.auth.dto.TokenResponse;
import com.ject.highfive.auth.repository.RefreshTokenRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.LoginCheckResult;
import com.ject.highfive.global.security.jwt.JwtProperties;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.support.RedisContainerConfig;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.redis.test.autoconfigure.DataRedisTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

// 로그인·다른 기기 로그인·재발급·로그아웃을 실제 Redis로 이어서 확인한다
@DataRedisTest
@Import({RedisContainerConfig.class, RefreshTokenRepository.class})
class AuthServiceRedisTest {

  private static final long USER_ID = 41L;
  private static final JwtProperties PROPERTIES =
      new JwtProperties(
          Base64.getEncoder()
              .encodeToString("test-secret-key-that-is-at-least-32-bytes!!".getBytes()),
          Duration.ofMinutes(30),
          Duration.ofDays(14));

  @Autowired RefreshTokenRepository refreshTokenRepository;
  @Autowired StringRedisTemplate redisTemplate;

  private AuthService authService;

  @BeforeEach
  void setUp() {
    redisTemplate.delete("refresh:" + USER_ID);
    authService =
        new AuthService(
            new JwtTokenProvider(PROPERTIES, Clock.systemUTC()),
            PROPERTIES,
            refreshTokenRepository,
            event -> {},
            userId -> LoginCheckResult.allowed());
  }

  private void assertRejected(String refreshToken, AuthErrorCode expected) {
    assertThatThrownBy(() -> authService.refresh(refreshToken))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(expected);
  }

  @Test
  @DisplayName("기기 A 로그인 뒤 기기 B가 로그인하면 A의 재발급은 AUTH_008, B는 계속 재발급된다")
  void loginElsewhereLogsOutOtherDevice() {
    TokenResponse deviceA = authService.issueTokens(USER_ID);
    TokenResponse deviceA2 = authService.refresh(deviceA.refreshToken());

    TokenResponse deviceB = authService.issueTokens(USER_ID);

    assertRejected(deviceA2.refreshToken(), AuthErrorCode.LOGGED_IN_ELSEWHERE);
    TokenResponse deviceB2 = authService.refresh(deviceB.refreshToken());
    assertThat(authService.refresh(deviceB2.refreshToken()).refreshToken()).isNotBlank();
  }

  @Test
  @DisplayName("같은 토큰으로 동시에 재발급하면 한 요청만 성공하고 나머지는 AUTH_004(AUTH_008 아님)")
  void concurrentRefreshWithSameToken() throws Exception {
    String refreshToken = authService.issueTokens(USER_ID).refreshToken();
    int threads = 8;
    ExecutorService executor = Executors.newFixedThreadPool(threads);
    CountDownLatch ready = new CountDownLatch(threads);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Object>> results = new ArrayList<>();
    try {
      for (int i = 0; i < threads; i++) {
        results.add(
            executor.submit(
                () -> {
                  ready.countDown();
                  start.await();
                  try {
                    return authService.refresh(refreshToken);
                  } catch (BusinessException e) {
                    return e.getErrorCode();
                  }
                }));
      }
      ready.await(5, TimeUnit.SECONDS);
      start.countDown();
      List<Object> outcomes = new ArrayList<>();
      for (Future<Object> result : results) {
        outcomes.add(result.get(10, TimeUnit.SECONDS));
      }

      List<TokenResponse> winners =
          outcomes.stream()
              .filter(TokenResponse.class::isInstance)
              .map(TokenResponse.class::cast)
              .toList();
      assertThat(winners).hasSize(1);
      assertThat(outcomes)
          .filteredOn(AuthErrorCode.class::isInstance)
          .hasSize(threads - 1)
          .containsOnly(AuthErrorCode.REFRESH_TOKEN_INVALID);
      assertThat(authService.refresh(winners.get(0).refreshToken()).refreshToken()).isNotBlank();
    } finally {
      executor.shutdownNow();
    }
  }

  @Test
  @DisplayName("같은 기기에서 이미 쓴 토큰을 다시 보내거나 로그아웃한 뒤 재발급하면 AUTH_004")
  void staleTokenAndLogoutAreAuth004() {
    TokenResponse tokens = authService.issueTokens(USER_ID);
    TokenResponse rotated = authService.refresh(tokens.refreshToken());

    assertRejected(tokens.refreshToken(), AuthErrorCode.REFRESH_TOKEN_INVALID);

    authService.logout(USER_ID);
    assertRejected(rotated.refreshToken(), AuthErrorCode.REFRESH_TOKEN_INVALID);
  }
}
