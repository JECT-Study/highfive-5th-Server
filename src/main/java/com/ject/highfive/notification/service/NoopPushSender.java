package com.ject.highfive.notification.service;

import java.util.List;
import lombok.extern.slf4j.Slf4j;

// FCM 키가 없을 때 쓴다. 보내지 않고 몇 건이었는지만 남긴다 (토큰·내용은 남기지 않음)
@Slf4j
public class NoopPushSender implements PushSender {

  @Override
  public void send(List<PushMessage> messages) {
    log.info("FCM 키가 없어 푸시 {}건을 보내지 않았습니다.", messages.size());
  }
}
