package com.ject.highfive.global.sms;

import lombok.extern.slf4j.Slf4j;

// 문자 키가 없을 때 쓰는 구현 (로컬·테스트·CI). 실제로 보내지 않고 로그로 남긴다.
// 개발 중 인증번호를 확인하려고 메시지는 남기고, 번호는 뒷자리만 남긴다
@Slf4j
public class LoggingSmsSender implements SmsSender {

  @Override
  public void send(String phone, String message) {
    log.info("[SMS 미발송] to=***{} message={}", phone.substring(phone.length() - 4), message);
  }
}
