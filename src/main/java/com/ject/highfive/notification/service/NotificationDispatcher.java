package com.ject.highfive.notification.service;

import com.ject.highfive.notification.entity.DeviceToken;
import com.ject.highfive.notification.repository.DeviceTokenRepository;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.repository.UserRestrictionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 알림 하나를 받는 사람들에게 보낸다.
// 1. 탈퇴 회원을 뺀다 (탈퇴 직후 늦게 도착한 알림이 쌓이지 않게)
// 2. 알림 페이지에 1행씩 저장한다 (푸시 설정과 상관없이 항상)
// 3. 알림 종류의 토글이 켜져 있고 이용 제한 중이 아니며 기기 토큰이 있는 사람에게 푸시를 보낸다
// 이벤트 리스너가 커밋 후 알림 스레드(notificationExecutor)에서 부른다
@Service
@RequiredArgsConstructor
public class NotificationDispatcher {

  private final UserRepository userRepository;
  private final UserRestrictionRepository userRestrictionRepository;
  private final DeviceTokenRepository deviceTokenRepository;
  private final NotificationWriter notificationWriter;
  private final PushSender pushSender;
  private final Clock clock;

  public void dispatch(NotificationCommand command) {
    List<User> receivers =
        userRepository.findAllById(command.receiverUserIds()).stream()
            .filter(user -> user.getStatus() != UserStatus.WITHDRAWN)
            .toList();
    if (receivers.isEmpty()) {
      return;
    }
    Map<Long, Long> notificationIds =
        notificationWriter.saveAll(command, receivers.stream().map(User::getId).toList());

    List<Long> pushReceiverIds =
        receivers.stream()
            .filter(user -> command.type().getPushToggle().isEnabledFor(user))
            .map(User::getId)
            .toList();
    if (pushReceiverIds.isEmpty()) {
      return;
    }
    // 이용 제한 중인 회원은 FCM 푸시 발송 대상에서 제외한다
    Set<Long> restrictedUserIds =
        new HashSet<>(
            userRestrictionRepository.findActiveRestrictedUserIds(
                pushReceiverIds, LocalDateTime.now(clock)));
    List<Long> allowedPushReceiverIds =
        pushReceiverIds.stream().filter(id -> !restrictedUserIds.contains(id)).toList();
    if (allowedPushReceiverIds.isEmpty()) {
      return;
    }
    List<PushMessage> messages =
        deviceTokenRepository.findAllByUserIdIn(allowedPushReceiverIds).stream()
            .map(token -> toPush(token, command, notificationIds.get(token.getUserId())))
            .toList();
    if (!messages.isEmpty()) {
      pushSender.send(messages);
    }
  }

  private static PushMessage toPush(
      DeviceToken token, NotificationCommand command, Long notificationId) {
    Map<String, String> data = new HashMap<>();
    data.put("type", command.type().name());
    data.put("notificationId", String.valueOf(notificationId));
    if (command.targetType() != null && command.targetId() != null) {
      data.put("targetType", command.targetType().name());
      data.put("targetId", String.valueOf(command.targetId()));
    }
    return new PushMessage(
        token.getUserId(), token.getToken(), command.title(), command.body(), data);
  }
}
