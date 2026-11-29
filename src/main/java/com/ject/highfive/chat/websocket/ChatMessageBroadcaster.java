package com.ject.highfive.chat.websocket;

import com.ject.highfive.chat.service.ChatMessageCreatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 저장된 메시지를 그 방을 구독 중인 클라이언트에게 보낸다.
// 커밋된 뒤에만 보내, 롤백된 메시지가 화면에 나타나지 않게 한다. 서비스는 WebSocket을 모른다
@Component
@RequiredArgsConstructor
public class ChatMessageBroadcaster {

  public static final String ROOM_TOPIC_PREFIX = "/topic/chat-rooms/";

  private final SimpMessagingTemplate messagingTemplate;

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void broadcast(ChatMessageCreatedEvent event) {
    messagingTemplate.convertAndSend(
        ROOM_TOPIC_PREFIX + event.message().chatRoomId(), event.message());
  }
}
