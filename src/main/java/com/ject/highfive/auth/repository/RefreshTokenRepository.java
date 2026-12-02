package com.ject.highfive.auth.repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

// 리프레시 토큰은 Redis refresh:{userId}에 사용자당 1개만 둔다 (동시 로그인 불가).
// 값은 "세션ID|토큰 SHA-256 해시": 세션 ID는 로그인마다 새로 만들고 재발급해도 이어 쓴다.
// Redis·AOF 파일이 유출돼도 토큰을 그대로 쓸 수 없도록 원문 대신 해시를 저장·비교한다
@Repository
@RequiredArgsConstructor
public class RefreshTokenRepository {

  private static final String KEY_PREFIX = "refresh:";
  private static final String SEPARATOR = "|";

  // 비교와 교체를 한 번에 해서 같은 리프레시 토큰으로 동시에 재발급해도 한 요청만 성공한다.
  // 1: 교체함, 0: 같은 세션인데 토큰이 다름(이미 쓴 토큰), -1: 세션이 다름(다른 기기 로그인), -2: 값 없음
  private static final RedisScript<Long> ROTATE_SCRIPT =
      RedisScript.of(
          """
          local current = redis.call('GET', KEYS[1])
          if not current then
            return -2
          end
          local sep = string.find(current, '|', 1, true)
          if not sep or sep == 1 then
            return -2
          end
          if string.sub(current, 1, sep - 1) ~= ARGV[1] then
            return -1
          end
          if string.sub(current, sep + 1) ~= ARGV[2] then
            return 0
          end
          redis.call('SET', KEYS[1], ARGV[1] .. '|' .. ARGV[3], 'PX', ARGV[4])
          return 1
          """,
          Long.class);

  private final StringRedisTemplate redisTemplate;

  public enum RotateResult {
    ROTATED,
    // 같은 로그인 세션에서 이미 교체된(쓴) 토큰
    STALE_TOKEN,
    // 그사이 다른 기기에서 새로 로그인해 세션이 바뀜
    OTHER_SESSION,
    // 로그아웃했거나 만료돼 저장된 값이 없음 (세션 ID 도입 전 형식도 여기)
    NOT_FOUND
  }

  // 로그인할 때마다 덮어쓰므로 다른 기기의 리프레시 토큰은 다음 재발급 때 거부된다
  public void save(Long userId, String sessionId, String refreshToken, Duration ttl) {
    redisTemplate.opsForValue().set(key(userId), value(sessionId, refreshToken), ttl);
  }

  public RotateResult rotate(
      Long userId, String sessionId, String oldToken, String newToken, Duration ttl) {
    requireSessionId(sessionId);
    Long result =
        redisTemplate.execute(
            ROTATE_SCRIPT,
            List.of(key(userId)),
            sessionId,
            hash(oldToken),
            hash(newToken),
            String.valueOf(ttl.toMillis()));
    if (result == null) {
      return RotateResult.NOT_FOUND;
    }
    return switch (result.intValue()) {
      case 1 -> RotateResult.ROTATED;
      case 0 -> RotateResult.STALE_TOKEN;
      case -1 -> RotateResult.OTHER_SESSION;
      default -> RotateResult.NOT_FOUND;
    };
  }

  public void deleteByUserId(Long userId) {
    redisTemplate.delete(key(userId));
  }

  private String key(Long userId) {
    return KEY_PREFIX + userId;
  }

  static String value(String sessionId, String refreshToken) {
    requireSessionId(sessionId);
    return sessionId + SEPARATOR + hash(refreshToken);
  }

  // 세션 ID는 저장값을 나누는 구분자(|)를 담을 수 없고 비어 있으면 안 된다. 서버가 만든 UUID만 오므로
  // 어기면 호출하는 쪽의 버그라 바로 실패시킨다
  private static void requireSessionId(String sessionId) {
    if (sessionId == null || sessionId.isBlank() || sessionId.contains(SEPARATOR)) {
      throw new IllegalArgumentException("세션 ID가 비었거나 구분자를 포함합니다.");
    }
  }

  static String hash(String token) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      // SHA-256은 모든 JVM이 반드시 제공한다
      throw new IllegalStateException(e);
    }
  }
}
