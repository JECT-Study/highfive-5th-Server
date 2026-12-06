package com.ject.highfive.global.sms;

// 문자 발송. SMS 업체가 정해지면 이 인터페이스의 구현만 바꾼다
public interface SmsSender {

  // phone은 숫자만 (01012345678)
  void send(String phone, String message);
}
