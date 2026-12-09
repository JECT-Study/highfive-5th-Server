package com.ject.highfive.user.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import com.ject.highfive.global.exception.UserRestrictionInfo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 회원 이용 제한 이력. 누적 제재 이력을 행 단위로 보관한다.
// liftedAt이 null이고 restrictedUntil이 null(영구)이거나 현재 시각보다 미래이면 제한 중이다
@Getter
@Entity
@Table(name = "user_restrictions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserRestriction extends BaseTimeEntity {

  public static final int REASON_MAX_LENGTH = 200;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  @Column(length = REASON_MAX_LENGTH)
  private String reason;

  // null이면 영구 제한
  @Column(name = "restricted_until")
  private LocalDateTime restrictedUntil;

  // 운영자가 수동 해제한 시각. null이면 해제되지 않음
  @Column(name = "lifted_at")
  private LocalDateTime liftedAt;

  @Builder
  private UserRestriction(
      Long userId, String reason, LocalDateTime restrictedUntil, LocalDateTime liftedAt) {
    this.userId = userId;
    this.reason = reason;
    this.restrictedUntil = restrictedUntil;
    this.liftedAt = liftedAt;
  }

  public boolean isActive(LocalDateTime now) {
    return liftedAt == null && (restrictedUntil == null || now.isBefore(restrictedUntil));
  }

  public void lift(LocalDateTime now) {
    this.liftedAt = now;
  }

  public String resolvedReason() {
    return reason == null || reason.isBlank() ? UserRestrictionInfo.DEFAULT_REASON : reason;
  }

  public UserRestrictionInfo toInfo() {
    return UserRestrictionInfo.of(resolvedReason(), restrictedUntil);
  }
}
