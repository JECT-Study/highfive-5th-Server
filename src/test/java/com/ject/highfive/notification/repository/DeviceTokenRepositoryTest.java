package com.ject.highfive.notification.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.notification.entity.DevicePlatform;
import com.ject.highfive.notification.entity.DeviceToken;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

// V28 마이그레이션으로 만든 MySQL 테이블에서 UNIQUE 제약과 토큰 정리 쿼리를 확인한다
@MySqlRepositoryTest
class DeviceTokenRepositoryTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 10, 12, 0);

  @Autowired DeviceTokenRepository deviceTokenRepository;
  @Autowired UserRepository userRepository;

  private Long newUser() {
    return userRepository.saveAndFlush(User.signUp()).getId();
  }

  private DeviceToken save(Long userId, String token) {
    return deviceTokenRepository.saveAndFlush(
        DeviceToken.builder()
            .userId(userId)
            .platform(DevicePlatform.IOS)
            .token(token)
            .lastUsedAt(NOW)
            .build());
  }

  @Test
  @DisplayName("같은 토큰은 두 계정에 함께 저장되지 않는다")
  void tokenIsUnique() {
    save(newUser(), "same-token");
    Long other = newUser();

    assertThatThrownBy(() -> save(other, "same-token"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("다른 계정이 가진 같은 토큰만 지운다")
  void deletesOthersHavingToken() {
    Long before = newUser();
    Long me = newUser();
    save(before, "moving-token");
    save(me, "my-token");

    assertThat(deviceTokenRepository.deleteOthersHavingToken("moving-token", me)).isEqualTo(1);
    assertThat(deviceTokenRepository.deleteOthersHavingToken("my-token", me)).isZero();
    assertThat(deviceTokenRepository.findAllByUserIdIn(List.of(before, me)))
        .extracting(DeviceToken::getToken)
        .containsExactly("my-token");
  }

  @Test
  @DisplayName("만료 토큰은 계정과 토큰이 모두 같을 때만 지운다 (그새 새 토큰으로 바뀌었으면 남긴다)")
  void deletesExpiredOnlyWhenTokenMatches() {
    Long me = newUser();
    save(me, "current-token");

    assertThat(deviceTokenRepository.deleteByUserIdAndToken(me, "old-token")).isZero();
    assertThat(deviceTokenRepository.deleteByUserIdAndToken(me, "current-token")).isEqualTo(1);
    assertThat(deviceTokenRepository.findByUserId(me)).isEmpty();
  }
}
