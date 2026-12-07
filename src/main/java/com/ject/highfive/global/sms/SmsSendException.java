package com.ject.highfive.global.sms;

// 문자를 보내지 못했을 때. 호출한 쪽이 화면에 맞는 오류 코드로 바꾼다
public class SmsSendException extends RuntimeException {

  public SmsSendException(String message) {
    super(message);
  }

  public SmsSendException(String message, Throwable cause) {
    super(message, cause);
  }
}
