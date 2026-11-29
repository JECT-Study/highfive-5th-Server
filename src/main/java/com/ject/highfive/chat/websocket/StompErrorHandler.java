package com.ject.highfive.chat.websocket;

import com.ject.highfive.global.exception.BusinessException;
import java.nio.charset.StandardCharsets;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

// 인터셉터에서 던진 BusinessException을 ERROR 프레임으로 바꾼다.
// message 헤더에 에러 코드(AUTH_002 등), 본문에 안내 문구를 넣어 앱이 토큰 만료를 구분하고 재연결할 수 있게 한다.
// STOMP 규약상 서버는 ERROR를 보낸 뒤 연결을 닫는다
public class StompErrorHandler extends StompSubProtocolErrorHandler {

  @Override
  public Message<byte[]> handleClientMessageProcessingError(
      Message<byte[]> clientMessage, Throwable ex) {
    BusinessException businessException = findBusinessException(ex);
    if (businessException == null) {
      return super.handleClientMessageProcessingError(clientMessage, ex);
    }
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.ERROR);
    accessor.setMessage(businessException.getErrorCode().getCode());
    accessor.setLeaveMutable(true);
    byte[] body = businessException.getErrorCode().getMessage().getBytes(StandardCharsets.UTF_8);
    return MessageBuilder.createMessage(body, accessor.getMessageHeaders());
  }

  // 인터셉터 예외는 MessageDeliveryException 등으로 감싸져 온다
  private static BusinessException findBusinessException(Throwable ex) {
    for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
      if (cause instanceof BusinessException businessException) {
        return businessException;
      }
    }
    return null;
  }
}
