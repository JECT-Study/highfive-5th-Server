package com.ject.highfive.booking.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BookingPhoneVerificationTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 10, 12, 0);

  private BookingPhoneVerification issue() {
    return BookingPhoneVerification.issue(1L, "01012345678", "123456", NOW);
  }

  @Test
  @DisplayName("인증번호는 3분 동안만 쓸 수 있다")
  void expiresAfterThreeMinutes() {
    BookingPhoneVerification verification = issue();

    assertThat(verification.isUsable(NOW.plusMinutes(2).plusSeconds(59))).isTrue();
    assertThat(verification.isUsable(NOW.plusMinutes(3))).isFalse();
  }

  @Test
  @DisplayName("3번 틀리면 5분 동안 잠근다")
  void locksAfterThreeFailures() {
    BookingPhoneVerification verification = issue();

    verification.fail(NOW);
    verification.fail(NOW);
    assertThat(verification.isLocked(NOW)).isFalse();
    verification.fail(NOW);

    assertThat(verification.isLocked(NOW.plusMinutes(4))).isTrue();
    assertThat(verification.isLocked(NOW.plusMinutes(5))).isFalse();
  }

  @Test
  @DisplayName("인증하면 재설정 토큰을 주고, 인증번호는 다시 쓸 수 없다")
  void verifiesOnce() {
    BookingPhoneVerification verification = issue();

    String token = verification.verify(NOW);

    assertThat(token).hasSize(32);
    assertThat(verification.isUsable(NOW)).isFalse();
  }

  @Test
  @DisplayName("재설정 토큰은 인증 후 10분 안에 한 번만 쓸 수 있다")
  void resetsOnceWithinTenMinutes() {
    BookingPhoneVerification verification = issue();
    verification.verify(NOW);

    assertThat(verification.canReset(NOW.plusMinutes(9))).isTrue();
    assertThat(verification.canReset(NOW.plusMinutes(10))).isFalse();

    verification.use(NOW.plusMinutes(1));
    assertThat(verification.canReset(NOW.plusMinutes(2))).isFalse();
  }

  @Test
  @DisplayName("보낸 지 1분이 지나야 다시 보낼 수 있다")
  void resendAfterOneMinute() {
    BookingPhoneVerification verification = issue();

    assertThat(verification.isRecentlyIssued(NOW.plusSeconds(59))).isTrue();
    assertThat(verification.isRecentlyIssued(NOW.plusSeconds(60))).isFalse();
  }

  @Test
  @DisplayName("보낸 시각 기준값은 만료 시각과 같은 계산이다")
  void expiresAtOfIssuedAt() {
    assertThat(BookingPhoneVerification.expiresAtOf(NOW)).isEqualTo(issue().getExpiresAt());
  }
}
