package com.ject.highfive.notification.service;

import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.Aps;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// FCM으로 푸시를 보낸다. 한 번에 최대 500건(sendEach 한도)씩 나눠 보낸다.
// 앱이 지워져 토큰이 만료(UNREGISTERED)되면 그 토큰을 지우고, 그 밖의 실패는 기록만 남긴다.
// 토큰·내용은 로그에 남기지 않는다
@Slf4j
@RequiredArgsConstructor
public class FcmPushSender implements PushSender {

  static final int BATCH_SIZE = 500;

  private final FirebaseMessaging firebaseMessaging;
  private final DeviceTokenService deviceTokenService;

  @Override
  public void send(List<PushMessage> messages) {
    for (int from = 0; from < messages.size(); from += BATCH_SIZE) {
      List<PushMessage> batch =
          messages.subList(from, Math.min(from + BATCH_SIZE, messages.size()));
      try {
        BatchResponse response =
            firebaseMessaging.sendEach(batch.stream().map(FcmPushSender::toMessage).toList());
        List<SendResponse> results = response.getResponses();
        for (int i = 0; i < results.size(); i++) {
          if (!results.get(i).isSuccessful()) {
            FirebaseMessagingException e = results.get(i).getException();
            handleFailure(batch.get(i), e == null ? null : e.getMessagingErrorCode());
          }
        }
      } catch (FirebaseMessagingException | RuntimeException e) {
        log.warn("푸시 {}건을 보내지 못했습니다.", batch.size(), e);
      }
    }
  }

  // 실패한 기기 하나를 처리한다 (FirebaseMessagingException은 만들기 어려워 오류 코드로 받아 테스트한다)
  void handleFailure(PushMessage message, MessagingErrorCode errorCode) {
    if (errorCode == MessagingErrorCode.UNREGISTERED) {
      try {
        deviceTokenService.deleteExpired(message.userId(), message.token());
      } catch (RuntimeException e) {
        log.warn("만료된 기기 토큰을 지우지 못했습니다. userId={}", message.userId(), e);
      }
      return;
    }
    log.warn("푸시를 보내지 못했습니다. userId={}, errorCode={}", message.userId(), errorCode);
  }

  private static Message toMessage(PushMessage message) {
    return Message.builder()
        .setToken(message.token())
        .setNotification(
            Notification.builder().setTitle(message.title()).setBody(message.body()).build())
        .putAllData(message.data())
        // iOS는 소리를 지정하지 않으면 조용히 도착한다
        .setApnsConfig(
            ApnsConfig.builder().setAps(Aps.builder().setSound("default").build()).build())
        .build();
  }
}
