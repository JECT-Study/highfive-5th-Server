package com.ject.highfive.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.auth.repository.RefreshTokenRepository.RotateResult;
import com.ject.highfive.support.RedisContainerConfig;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.redis.test.autoconfigure.DataRedisTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

@DataRedisTest
@Import({RedisContainerConfig.class, RefreshTokenRepository.class})
class RefreshTokenRepositoryTest {

  private static final Duration TTL = Duration.ofDays(14);
  private static final String KEY = "refresh:7";
  private static final String SESSION = "session-a";

  @Autowired RefreshTokenRepository refreshTokenRepository;
  @Autowired StringRedisTemplate redisTemplate;

  @BeforeEach
  void clear() {
    redisTemplate.delete(KEY);
  }

  private String stored() {
    return redisTemplate.opsForValue().get(KEY);
  }

  @Test
  @DisplayName("refresh:{userId}에 \"세션ID|해시\"를 만료 시간과 함께 저장하고, 다시 저장하면 덮어쓴다")
  void saveOverwritesWithTtl() {
    refreshTokenRepository.save(7L, "session-a", "first", TTL);
    refreshTokenRepository.save(7L, "session-b", "second", TTL);

    assertThat(stored()).isEqualTo("session-b|" + RefreshTokenRepository.hash("second"));
    assertThat(redisTemplate.getExpire(KEY)).isPositive().isLessThanOrEqualTo(TTL.toSeconds());
  }

  @Test
  @DisplayName("같은 세션의 저장된 토큰이면 새 토큰으로 바꾸고(세션 ID 유지) 만료 시간을 다시 잡는다")
  void rotateReplacesMatchingToken() {
    refreshTokenRepository.save(7L, SESSION, "old", Duration.ofMinutes(1));

    RotateResult result = refreshTokenRepository.rotate(7L, SESSION, "old", "new", TTL);

    assertThat(result).isEqualTo(RotateResult.ROTATED);
    assertThat(stored()).isEqualTo(SESSION + "|" + RefreshTokenRepository.hash("new"));
    assertThat(redisTemplate.getExpire(KEY)).isGreaterThan(Duration.ofMinutes(1).toSeconds());
  }

  @Test
  @DisplayName("다른 기기에서 로그인해 세션이 바뀌었으면 OTHER_SESSION, 바꾸지 않는다")
  void rotateDetectsOtherSession() {
    refreshTokenRepository.save(7L, "new-device", "current", TTL);

    assertThat(refreshTokenRepository.rotate(7L, SESSION, "old", "new", TTL))
        .isEqualTo(RotateResult.OTHER_SESSION);
    assertThat(stored()).isEqualTo("new-device|" + RefreshTokenRepository.hash("current"));
  }

  @Test
  @DisplayName("같은 토큰으로 두 번 바꾸면 두 번째는 STALE_TOKEN(이미 쓴 토큰)")
  void rotateSucceedsOnlyOnce() {
    refreshTokenRepository.save(7L, SESSION, "old", TTL);

    assertThat(refreshTokenRepository.rotate(7L, SESSION, "old", "new1", TTL))
        .isEqualTo(RotateResult.ROTATED);
    assertThat(refreshTokenRepository.rotate(7L, SESSION, "old", "new2", TTL))
        .isEqualTo(RotateResult.STALE_TOKEN);
    assertThat(stored()).isEqualTo(SESSION + "|" + RefreshTokenRepository.hash("new1"));
  }

  @Test
  @DisplayName("값이 없거나(로그아웃·만료) 세션 ID 도입 전 형식이면 NOT_FOUND")
  void rotateWithoutStoredSession() {
    assertThat(refreshTokenRepository.rotate(7L, SESSION, "old", "new", TTL))
        .isEqualTo(RotateResult.NOT_FOUND);
    assertThat(redisTemplate.hasKey(KEY)).isFalse();

    redisTemplate.opsForValue().set(KEY, RefreshTokenRepository.hash("old"));
    assertThat(refreshTokenRepository.rotate(7L, SESSION, "old", "new", TTL))
        .isEqualTo(RotateResult.NOT_FOUND);

    // 세션 ID가 빈 깨진 값도 다른 세션(AUTH_008)이 아니라 값 없음으로 본다
    redisTemplate.opsForValue().set(KEY, "|" + RefreshTokenRepository.hash("old"));
    assertThat(refreshTokenRepository.rotate(7L, SESSION, "old", "new", TTL))
        .isEqualTo(RotateResult.NOT_FOUND);
  }

  @Test
  @DisplayName("세션 ID가 비었거나 구분자(|)를 담고 있으면 저장·교체하지 않고 바로 실패한다")
  void rejectsInvalidSessionId() {
    for (String invalid : new String[] {null, "", "   ", "a|b"}) {
      assertThatThrownBy(() -> refreshTokenRepository.save(7L, invalid, "token", TTL))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> refreshTokenRepository.rotate(7L, invalid, "old", "new", TTL))
          .isInstanceOf(IllegalArgumentException.class);
    }
    assertThat(redisTemplate.hasKey(KEY)).isFalse();
  }

  @Test
  @DisplayName("로그아웃하면 지운다")
  void deleteRemovesToken() {
    refreshTokenRepository.save(7L, SESSION, "token", TTL);

    refreshTokenRepository.deleteByUserId(7L);

    assertThat(redisTemplate.hasKey(KEY)).isFalse();
  }

  @Test
  @DisplayName("토큰 원문이 아니라 SHA-256 해시를 저장한다")
  void storesHashNotRawToken() {
    refreshTokenRepository.save(7L, SESSION, "raw-refresh-token", TTL);

    assertThat(stored()).doesNotContain("raw-refresh-token").matches(SESSION + "\\|[0-9a-f]{64}");
  }
}
