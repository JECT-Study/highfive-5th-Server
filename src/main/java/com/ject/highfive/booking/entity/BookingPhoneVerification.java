package com.ject.highfive.booking.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 비밀번호 분실(#39) 문자 인증. 인증번호 6자리는 3분 동안 유효하고, 3번 틀리면 5분 동안 잠근다.
// 인증에 성공하면 재설정 토큰을 주고, 10분 안에 한 번만 새 비밀번호를 정할 수 있다
@Getter
@Entity
@Table(name = "booking_phone_verifications")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingPhoneVerification extends BaseTimeEntity {

  private static final int MAX_FAILURES = 3;
  private static final Duration CODE_TTL = Duration.ofMinutes(3);
  private static final Duration LOCK_DURATION = Duration.ofMinutes(5);
  private static final Duration RESET_TTL = Duration.ofMinutes(10);

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "ticket_page_id", nullable = false)
  private Long ticketPageId;

  @Column(name = "phone", nullable = false, length = 11)
  private String phone;

  @Column(name = "code", nullable = false, length = 6)
  private String code;

  @Column(name = "expires_at", nullable = false)
  private LocalDateTime expiresAt;

  @Column(name = "failed_count", nullable = false)
  private int failedCount;

  @Column(name = "locked_until")
  private LocalDateTime lockedUntil;

  @Column(name = "verified_at")
  private LocalDateTime verifiedAt;

  @Column(name = "reset_token", length = 32)
  private String resetToken;

  @Column(name = "used_at")
  private LocalDateTime usedAt;

  private BookingPhoneVerification(
      Long ticketPageId, String phone, String code, LocalDateTime expiresAt) {
    this.ticketPageId = ticketPageId;
    this.phone = phone;
    this.code = code;
    this.expiresAt = expiresAt;
  }

  public static BookingPhoneVerification issue(
      Long ticketPageId, String phone, String code, LocalDateTime now) {
    return new BookingPhoneVerification(ticketPageId, phone, code, now.plus(CODE_TTL));
  }

  // 3번 틀린 뒤 5분 동안은 확인도, 새 인증번호 받기도 막는다
  public boolean isLocked(LocalDateTime now) {
    return lockedUntil != null && now.isBefore(lockedUntil);
  }

  // 만료됐거나 이미 인증에 쓴 인증번호는 다시 쓸 수 없다
  public boolean isUsable(LocalDateTime now) {
    return verifiedAt == null && now.isBefore(expiresAt);
  }

  public boolean matches(String input) {
    return code.equals(input);
  }

  public void fail(LocalDateTime now) {
    failedCount++;
    if (failedCount >= MAX_FAILURES) {
      lockedUntil = now.plus(LOCK_DURATION);
    }
  }

  // 인증 성공. 새 비밀번호 설정에 쓸 토큰을 만든다
  public String verify(LocalDateTime now) {
    this.verifiedAt = now;
    this.resetToken = UUID.randomUUID().toString().replace("-", "");
    return resetToken;
  }

  public boolean canReset(LocalDateTime now) {
    return verifiedAt != null && usedAt == null && now.isBefore(verifiedAt.plus(RESET_TTL));
  }

  public void use(LocalDateTime now) {
    this.usedAt = now;
  }
}
