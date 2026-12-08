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

// 알림 페이지의 알림 1건. 받는 사람 1명당 1행이고, 푸시 토글과 상관없이 항상 쌓인다
@Getter
@Entity
@Table(name = "notifications")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification extends BaseTimeEntity {

  public static final int TITLE_MAX_LENGTH = 100;
  public static final int BODY_MAX_LENGTH = 300;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "receiver_user_id", nullable = false)
  private Long receiverUserId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private NotificationType type;

  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  private String title;

  @Column(length = BODY_MAX_LENGTH)
  private String body;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_type")
  private NotificationTargetType targetType;

  @Column(name = "target_id")
  private Long targetId;

  // null이면 안 읽음
  @Column(name = "read_at")
  private LocalDateTime readAt;

  @Builder
  private Notification(
      Long receiverUserId,
      NotificationType type,
      String title,
      String body,
      NotificationTargetType targetType,
      Long targetId) {
    this.receiverUserId = receiverUserId;
    this.type = type;
    this.title = title;
    this.body = body;
    this.targetType = targetType;
    this.targetId = targetId;
  }

  public boolean isRead() {
    return readAt != null;
  }

  // 이미 읽은 알림은 처음 읽은 시각을 그대로 둔다
  public void read(LocalDateTime now) {
    if (readAt == null) {
      readAt = now;
    }
  }
}
