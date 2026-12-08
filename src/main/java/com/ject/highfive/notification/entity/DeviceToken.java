package com.ject.highfive.notification.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 푸시를 보낼 기기(FCM 등록 토큰). 동시 로그인은 1대만 되므로 회원당 1행이다
@Getter
@Entity
@Table(name = "device_tokens")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceToken extends BaseTimeEntity {

  public static final int TOKEN_MAX_LENGTH = 512;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "user_id", nullable = false, unique = true)
  private Long userId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private DevicePlatform platform;

  @Column(nullable = false, unique = true, length = TOKEN_MAX_LENGTH)
  private String token;

  @Column(name = "last_used_at", nullable = false)
  private LocalDateTime lastUsedAt;

  @Builder
  private DeviceToken(
      Long userId, DevicePlatform platform, String token, LocalDateTime lastUsedAt) {
    this.userId = userId;
    this.platform = platform;
    this.token = token;
    this.lastUsedAt = lastUsedAt;
  }

  // 같은 기기의 재등록이든 다른 기기 로그인이든 지금 기기 값으로 바꾼다. 이전 기기로는 푸시가 가지 않는다
  public void replace(DevicePlatform platform, String token, LocalDateTime now) {
    this.platform = platform;
    this.token = token;
    this.lastUsedAt = now;
  }
}
