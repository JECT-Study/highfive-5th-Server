package com.ject.highfive.notification.service;

import com.ject.highfive.notification.entity.DeviceToken;
import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.entity.PushToggle;
import com.ject.highfive.notification.repository.DeviceTokenRepository;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.repository.UserRestrictionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 알림을 받는 사람들에게 보낸다.
// - dispatch: 알림 페이지에 1행씩 저장하고(푸시 설정과 상관없이 항상) 푸시를 보낸다
// - pushOnly: 저장하지 않고 푸시만 보낸다. 채팅 새 메시지처럼 자주 와서 알림 페이지에 쌓으면 안 되는 알림
// 공통: 탈퇴 회원을 빼고(탈퇴 직후 늦게 도착한 알림이 가지 않게), 알림 종류의 토글이 켜져 있고
// 이용 제한 중이 아니며 기기 토큰이 있는 사람에게만 푸시를 보낸다.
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
    List<User> receivers = activeUsers(command.receiverUserIds());
    if (receivers.isEmpty()) {
      return;
    }
    Map<Long, Long> notificationIds =
        notificationWriter.saveAll(command, receivers.stream().map(User::getId).toList());
    push(
        receivers,
        command.type().getPushToggle(),
        token -> toPush(token, command, notificationIds.get(token.getUserId())));
  }

  // data는 앱이 푸시를 눌렀을 때 쓰는 값이다. FCM 규칙대로 모두 문자열이어야 한다
  public void pushOnly(
      PushToggle toggle,
      Collection<Long> receiverUserIds,
      String title,
      String body,
      Map<String, String> data) {
    final String pushTitle = NotificationCommand.cut(title, Notification.TITLE_MAX_LENGTH);
    final String pushBody = NotificationCommand.cut(body, Notification.BODY_MAX_LENGTH);
    push(
        activeUsers(receiverUserIds),
        toggle,
        token -> new PushMessage(token.getUserId(), token.getToken(), pushTitle, pushBody, data));
  }

  private List<User> activeUsers(Collection<Long> userIds) {
    return userRepository.findAllById(userIds).stream()
        .filter(user -> user.getStatus() != UserStatus.WITHDRAWN)
        .toList();
  }

  private void push(
      List<User> receivers, PushToggle toggle, Function<DeviceToken, PushMessage> toMessage) {
    List<Long> pushReceiverIds =
        receivers.stream().filter(toggle::isEnabledFor).map(User::getId).toList();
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
            .map(toMessage)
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
