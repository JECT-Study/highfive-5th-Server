package com.ject.highfive.chat.websocket;

import com.ject.highfive.band.service.BandLeaderDelegatedEvent;
import com.ject.highfive.band.service.BandMemberRemovedEvent;
import com.ject.highfive.chat.service.ChatRoomLeftEvent;
import com.ject.highfive.chat.service.ChatRoomService;
import com.ject.highfive.concert.service.ConcertTeamRemovedEvent;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.user.service.UserWithdrawnEvent;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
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

// 권한이 없어진 채팅방 구독을 끊는다 (JECT-82, 기획서 #20·#22 "공연에서 빠지면 공연 채팅방에서도 자동으로 나가진다").
// 구독 권한은 SUBSCRIBE 때 한 번만 확인하므로, 이게 없으면 이미 열어 둔 채팅방에서 메시지를 계속 받는다.
// REST 조회와 새 구독은 매번 권한을 확인하므로 이 클래스 없이도 막힌다.
// 이벤트마다 관련된 구독만 골라 권한을 다시 확인하고, 없으면 끊는다.
// - 참여 밴드 빼기: 그 공연 채팅방의 구독 전체. 남은 팀에도 속한 회원은 확인을 통과해 유지된다
// - 팀원 내보내기: 내보낸 회원의 채팅 구독 전체
// - 대표자 위임: 이전 대표자의 채팅 구독 전체. 문의방은 끊기고, 팀원으로 남는 공연 채팅방은 확인을 통과해 유지된다
// - 채팅방 나가기: 그 방의 구독 전체. 나간 쪽은 끊기고 남은 쪽은 확인을 통과해 유지된다
// - 탈퇴: 탈퇴 회원의 구독 전체. 탈퇴로 삭제된 밴드가 있으면 그 밴드 멤버도 빠지므로 모든 채팅 구독
// 커밋 직전에 들어온 SUBSCRIBE가 이 확인이 끝난 뒤에 등록되면 구독이 남을 수 있다.
// 막으려면 수신자별 전송으로 바꿔야 해서 하지 않는다 (심화). 서비스는 WebSocket을 모른다
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatSubscriptionRevoker {

  private final SimpUserRegistry userRegistry;
  private final ChatRoomService chatRoomService;
  private final MessageChannel clientInboundChannel;

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onTeamRemoved(ConcertTeamRemovedEvent event) {
    run(
        "concertId=" + event.concertId() + ", bandId=" + event.bandId(),
        () ->
            chatRoomService
                .findConcertRoomId(event.concertId())
                .ifPresent(roomId -> revoke(s -> roomId.equals(roomIdOf(s)))));
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onMemberRemoved(BandMemberRemovedEvent event) {
    run(
        "bandId=" + event.bandId() + ", userId=" + event.removedUserId(),
        () -> revoke(s -> isUser(s, event.removedUserId())));
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onLeaderDelegated(BandLeaderDelegatedEvent event) {
    run(
        "bandId=" + event.bandId() + ", userId=" + event.previousLeaderUserId(),
        () -> revoke(s -> isUser(s, event.previousLeaderUserId())));
  }

  // 나가기는 트랜잭션 없이 저장을 끝낸 뒤 발행하므로 커밋을 기다리지 않고 바로 받는다.
  // @TransactionalEventListener는 트랜잭션 밖에서 발행된 이벤트를 받지 않는다
  @EventListener
  public void onRoomLeft(ChatRoomLeftEvent event) {
    run("roomId=" + event.roomId(), () -> revoke(s -> event.roomId().equals(roomIdOf(s))));
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onUserWithdrawn(UserWithdrawnEvent event) {
    // 탈퇴로 삭제된 밴드의 다른 멤버도 그 밴드의 방에서 빠진다. 누가 멤버였는지는 이벤트에 없어 모두 확인한다
    Predicate<SimpSubscription> target =
        event.deletedBandIds().isEmpty() ? s -> isUser(s, event.userId()) : s -> true;
    run("userId=" + event.userId(), () -> revoke(target));
  }

  // 본 작업(팀 빼기·내보내기·위임·탈퇴·나가기)은 이미 끝났다. 구독이 남는 것보다 그 API가 실패로 보이는 게 더 나쁘므로 기록만 남긴다
  private void run(String target, Runnable action) {
    try {
      action.run();
    } catch (RuntimeException e) {
      log.error("권한이 없어진 채팅 구독을 끊지 못했습니다. {}", target, e);
    }
  }

  // 채팅방 구독 중 target에 해당하는 구독의 권한을 다시 확인하고, 없으면 끊는다
  private void revoke(Predicate<SimpSubscription> target) {
    for (SimpSubscription subscription :
        userRegistry.findSubscriptions(s -> roomIdOf(s) != null && target.test(s))) {
      if (!canSubscribe(roomIdOf(subscription), subscription)) {
        unsubscribe(subscription);
      }
    }
  }

  // /topic/chat-rooms/{roomId}가 아니면 null
  private static Long roomIdOf(SimpSubscription subscription) {
    String destination = subscription.getDestination();
    if (destination == null || !destination.startsWith(ChatMessageBroadcaster.ROOM_TOPIC_PREFIX)) {
      return null;
    }
    try {
      return Long.valueOf(destination.substring(ChatMessageBroadcaster.ROOM_TOPIC_PREFIX.length()));
    } catch (NumberFormatException e) {
      return null;
    }
  }

  // CONNECT에서 회원 id를 Principal 이름으로 넣었다 (StompAuthChannelInterceptor)
  private static boolean isUser(SimpSubscription subscription, Long userId) {
    return String.valueOf(userId).equals(subscription.getSession().getUser().getName());
  }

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
