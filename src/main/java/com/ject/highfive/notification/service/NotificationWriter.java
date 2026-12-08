package com.ject.highfive.notification.service;

import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.repository.NotificationRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// 알림 페이지에 저장한다. 커밋 후(AFTER_COMMIT) 이벤트 처리에서 불리므로 새 트랜잭션으로 연다.
// 같은 스레드에서 실행될 때(테스트) 평범한 @Transactional이면 이미 커밋된 트랜잭션에 합류해
// 저장이 커밋되지 않는다
@Component
@RequiredArgsConstructor
class NotificationWriter {

  private final NotificationRepository notificationRepository;

  // 받는 사람 id → 저장한 알림 id (푸시 데이터에 실어 앱이 눌렀을 때 읽음 처리에 쓴다)
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public Map<Long, Long> saveAll(NotificationCommand command, List<Long> receiverUserIds) {
    List<Notification> saved =
        notificationRepository.saveAll(
            receiverUserIds.stream()
                .map(
                    receiverUserId ->
                        Notification.builder()
                            .receiverUserId(receiverUserId)
                            .type(command.type())
                            .title(command.title())
                            .body(command.body())
                            .targetType(command.targetType())
                            .targetId(command.targetId())
                            .build())
                .toList());
    return saved.stream()
        .collect(Collectors.toMap(Notification::getReceiverUserId, Notification::getId));
  }
}
