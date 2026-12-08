package com.ject.highfive.notification.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum NotificationErrorCode implements ErrorCode {
  // 없는 알림이거나 다른 회원의 알림. 다른 회원 알림이 있는지 드러나지 않게 같은 404로 답한다
  NOTIFICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "NOTIFICATION_001", "알림을 찾을 수 없습니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
