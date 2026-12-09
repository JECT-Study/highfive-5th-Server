package com.ject.highfive.chat.websocket;

import com.ject.highfive.chat.service.ChatRoomService;
import com.ject.highfive.concert.service.ConcertTeamRemovedEvent;
import com.ject.highfive.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.simp.user.SimpSubscription;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 공연에서 팀이 빠지면 그 공연 채팅방을 이미 구독 중인 회원의 권한을 다시 확인해, 권한이 없어진 구독을 끊는다.
// 구독 권한은 SUBSCRIBE 때 한 번만 확인하므로, 이게 없으면 빠진 팀이 계속 메시지를 받는다.
// 남은 팀과 빠진 팀에 함께 속한 회원은 확인을 통과하므로 구독이 유지된다.
// 커밋 직전에 들어온 SUBSCRIBE가 아직 JOINED로 보이고 이 확인이 끝난 뒤에 등록되면 구독이 남을 수 있다.
// 막으려면 수신자별 전송으로 바꿔야 해서 하지 않는다. 서비스는 WebSocket을 모른다
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatSubscriptionRevoker {

  private final SimpUserRegistry userRegistry;
  private final ChatRoomService chatRoomService;
  private final MessageChannel clientInboundChannel;

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void revokeRemovedTeamSubscriptions(ConcertTeamRemovedEvent event) {
    try {
      chatRoomService
          .findConcertRoomId(event.concertId())
          .ifPresent(
              roomId -> {
                String topic = ChatMessageBroadcaster.ROOM_TOPIC_PREFIX + roomId;
                for (SimpSubscription subscription :
                    userRegistry.findSubscriptions(s -> topic.equals(s.getDestination()))) {
                  if (!canSubscribe(roomId, subscription)) {
                    unsubscribe(subscription);
                  }
                }
              });
    } catch (RuntimeException e) {
      // 팀 빼기는 이미 끝났다. 구독이 남는 것보다 빼기 API가 실패로 보이는 게 더 나쁘므로 기록만 남긴다
      log.error(
          "빠진 팀의 채팅 구독을 끊지 못했습니다. concertId={}, bandId={}", event.concertId(), event.bandId(), e);
    }
  }

  // CONNECT에서 회원 id를 Principal 이름으로 넣었다 (StompAuthChannelInterceptor)
  private boolean canSubscribe(Long roomId, SimpSubscription subscription) {
    try {
      chatRoomService.checkSubscribable(
          roomId, Long.valueOf(subscription.getSession().getUser().getName()));
      return true;
    } catch (BusinessException e) {
      return false;
    }
  }

  // 클라이언트가 UNSUBSCRIBE를 보낸 것과 같은 프레임을 브로커에 넣는다
  private void unsubscribe(SimpSubscription subscription) {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.UNSUBSCRIBE);
    accessor.setSessionId(subscription.getSession().getId());
    accessor.setSubscriptionId(subscription.getId());
    accessor.setLeaveMutable(true);
    Message<byte[]> message =
        MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    clientInboundChannel.send(message);
  }
}
