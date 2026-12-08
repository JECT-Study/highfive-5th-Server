package com.ject.highfive.notification.dto;

import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.entity.NotificationCategory;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record NotificationResponse(
    Long id,
    @Schema(description = "알림 페이지 분류 (ROLE·CONCERT_NEWS·INQUIRY·TICKET)")
        NotificationCategory category,
    NotificationType type,
    String title,
    @Schema(description = "본문 요약. 없으면 null", nullable = true) String body,
    @Schema(description = "누르면 이동할 대상 종류. 없으면 null", nullable = true)
        NotificationTargetType targetType,
    @Schema(description = "누르면 이동할 대상 id. 없으면 null", nullable = true) Long targetId,
    boolean isRead,
    LocalDateTime createdAt) {

  public static NotificationResponse from(Notification notification) {
    return new NotificationResponse(
        notification.getId(),
        notification.getType().getCategory(),
        notification.getType(),
        notification.getTitle(),
        notification.getBody(),
        notification.getTargetType(),
        notification.getTargetId(),
        notification.isRead(),
        notification.getCreatedAt());
  }
}
