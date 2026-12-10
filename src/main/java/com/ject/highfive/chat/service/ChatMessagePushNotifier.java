package com.ject.highfive.chat.service;

import com.ject.highfive.chat.dto.ChatMessageResponse;
import com.ject.highfive.chat.dto.ChatRoomDetailResponse;
import com.ject.highfive.chat.entity.ChatMessageType;
import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import com.ject.highfive.chat.repository.ChatRoomUserStateRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.notification.config.NotificationAsyncConfig;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.PushToggle;
import com.ject.highfive.notification.service.NotificationDispatcher;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 새 메시지 푸시 (JECT-82, 기획서 #19·#30·#57).
// - 받는 사람: 방에 참여한 밴드들의 지금 대표자, 이 방에서 상대를 차단한 사람(#60), 공연 채팅방을 나간 사람(#22). 보낸 사람과 이 방 알림을 끈 사람(#22)은
// 뺀다
// - 채팅 푸시 토글·탈퇴·이용 제한은 NotificationDispatcher가 거른다
// - 메시지마다 오므로 알림 페이지에는 쌓지 않고 푸시만 보낸다
// - 시스템 메시지(수락·거절·대표자 변경)는 보내지 않는다. 수락·위임은 따로 알림이 간다
// 커밋된 뒤 알림 스레드에서 보낸다. 실패해도 메시지 전송은 이미 끝났으므로 기록만 남긴다
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatMessagePushNotifier {

  public static final String PUSH_TYPE = "CHAT_MESSAGE";
  private static final String DEFAULT_TITLE = "새 메시지";

  private final ChatRoomRepository chatRoomRepository;
  private final ChatRoomParticipants chatRoomParticipants;
  private final ChatBandReader chatBandReader;
  private final ChatRoomUserStateRepository chatRoomUserStateRepository;
  private final ConcertRepository concertRepository;
  private final NotificationDispatcher notificationDispatcher;

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onMessageCreated(ChatMessageCreatedEvent event) {
    ChatMessageResponse message = event.message();
    if (message.type() != ChatMessageType.TEXT) {
      return;
    }
    try {
      chatRoomRepository.findById(message.chatRoomId()).ifPresent(room -> push(room, message));
    } catch (RuntimeException e) {
      log.error(
          "새 메시지 푸시를 보내지 못했습니다. roomId={}, messageId={}",
          message.chatRoomId(),
          message.messageId(),
          e);
    }
  }

  private void push(ChatRoom room, ChatMessageResponse message) {
    Set<Long> receivers =
        new HashSet<>(chatBandReader.findLeaderUserIds(chatRoomParticipants.bandIdsOf(room)));
    receivers.remove(message.senderUserId());

    if (receivers.isEmpty()) {
      return;
    }

    receivers.removeAll(chatRoomUserStateRepository.findMutedUserIds(room.getId(), receivers));
    receivers.removeAll(chatRoomUserStateRepository.findBlockedUserIds(room.getId(), receivers));

    // 공연 채팅방을 나간 사람 (#22). 문의방은 한쪽이 나가면 보내기가 막혀 따로 거르지 않는다
    if (room.isConcertRoom()) {
      receivers.removeAll(chatRoomUserStateRepository.findLeftUserIds(room.getId(), receivers));
    }

    if (receivers.isEmpty()) {
      return;
    }

    String senderBandName = senderBandNames(message);

    notificationDispatcher.pushOnly(
        PushToggle.CHAT,
        receivers,
        title(room, senderBandName),
        body(room, senderBandName, message.content()),
        Map.of(
            "type", PUSH_TYPE,
            "targetType", NotificationTargetType.CHAT_ROOM.name(),
            "targetId", String.valueOf(room.getId())));
  }

  // 문의방은 받는 사람의 상대인 보낸 밴드 이름, 공연 채팅방은 공연 제목
  private String title(ChatRoom room, String senderBandName) {
    if (room.isConcertRoom()) {
      return concertRepository
          .findById(room.getConcertId())
          .map(Concert::getTitle)
          .orElse(DEFAULT_TITLE);
    }
    return senderBandName == null ? DEFAULT_TITLE : senderBandName;
  }

  // 공연 채팅방은 여러 팀이 있으므로 어느 팀이 보냈는지 앞에 붙인다
  private static String body(ChatRoom room, String senderBandName, String content) {
    if (room.isConcertRoom() && senderBandName != null) {
      return senderBandName + ": " + content;
    }
    return content;
  }

  // 보낸 팀 이름. 두 팀 모두의 대표자면 "A, B"
  private static String senderBandNames(ChatMessageResponse message) {
    String names =
        message.senderBands().stream()
            .map(ChatRoomDetailResponse.BandResponse::name)
            .filter(Objects::nonNull)
            .collect(Collectors.joining(", "));
    return names.isEmpty() ? null : names;
  }
}
