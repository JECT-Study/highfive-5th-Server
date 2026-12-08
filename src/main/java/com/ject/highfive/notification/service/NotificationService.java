package com.ject.highfive.notification.service;

import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.notification.dto.NotificationResponse;
import com.ject.highfive.notification.dto.UnreadCountResponse;
import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.exception.NotificationErrorCode;
import com.ject.highfive.notification.repository.NotificationRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 알림 페이지: 내 알림 목록·안 읽은 수·읽음 처리. 알림을 만드는 쪽은 다음 단계(이벤트 리스너)에서 붙인다
@Service
@RequiredArgsConstructor
public class NotificationService {

  private final NotificationRepository notificationRepository;
  private final Clock clock;

  // page는 1부터
  @Transactional(readOnly = true)
  public PageResponse<NotificationResponse> getMyNotifications(Long userId, int page, int size) {
    return PageResponse.from(
        notificationRepository
            .findByReceiverUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(page - 1, size))
            .map(NotificationResponse::from));
  }

  @Transactional(readOnly = true)
  public UnreadCountResponse countUnread(Long userId) {
    return new UnreadCountResponse(
        notificationRepository.countByReceiverUserIdAndReadAtIsNull(userId));
  }

  // 이미 읽은 알림을 다시 읽어도 성공 (처음 읽은 시각 유지)
  @Transactional
  public void read(Long userId, Long notificationId) {
    Notification notification =
        notificationRepository
            .findByIdAndReceiverUserId(notificationId, userId)
            .orElseThrow(() -> new BusinessException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));
    notification.read(LocalDateTime.now(clock));
  }

  @Transactional
  public void readAll(Long userId) {
    notificationRepository.readAll(userId, LocalDateTime.now(clock));
  }
}
