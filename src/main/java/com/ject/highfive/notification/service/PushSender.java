package com.ject.highfive.notification.service;

import java.util.List;

// 푸시 발송. FCM 키가 있으면 FcmPushSender, 없으면(로컬·테스트·키를 넣기 전 dev) NoopPushSender.
// 구현체는 예외를 던지지 않는다: 푸시 실패가 알림 페이지 저장이나 다른 기기 발송을 막지 않게 한다
public interface PushSender {

  void send(List<PushMessage> messages);
}
