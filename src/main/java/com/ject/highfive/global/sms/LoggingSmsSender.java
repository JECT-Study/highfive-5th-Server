package com.ject.highfive.global.sms;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// SMS 업체 연동 전 임시 구현. 실제로 보내지 않고 로그로 남긴다.
// 개인정보라 번호는 뒷자리만 남긴다
// TODO: SMS 업체가 정해지면 실제 발송 구현으로 바꾼다 (JECT-113)
@Slf4j
@Component
public class LoggingSmsSender implements SmsSender {

  @Override
  public void send(String phone, String message) {
    log.info("[SMS 미발송] to=***{} message={}", phone.substring(phone.length() - 4), message);
  }
}
