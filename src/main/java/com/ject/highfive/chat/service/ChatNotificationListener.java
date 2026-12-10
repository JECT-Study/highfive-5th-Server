package com.ject.highfive.chat.service;

import com.ject.highfive.band.service.BandLeaderDelegatedEvent;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.notification.config.NotificationAsyncConfig;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.notification.service.NotificationCommand;
import com.ject.highfive.notification.service.NotificationDispatcher;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 채팅 관련 알림 (JECT-82). 알림 페이지에 쌓고 푸시를 보낸다 (NotificationDispatcher.dispatch).
// - 새 문의 (#57, #59): 문의를 받은 밴드의 대표자에게. 문의 채팅방이 처음 생길 때 한 번만
// - 합류 (#21, #57): 합류한 밴드의 멤버 전원에게. 수락한 사람은 뺀다
// - 대표자 위임 (#20): 새 대표자에게
// 커밋된 뒤 알림 스레드에서 보낸다. 실패해도 본 작업은 이미 끝났으므로 기록만 남긴다
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatNotificationListener {

  private static final String UNKNOWN_NICKNAME = "멤버";

  private final ChatBandReader chatBandReader;
  private final UserRepository userRepository;
  private final ConcertRepository concertRepository;
  private final NotificationDispatcher notificationDispatcher;

  // "{닉네임}님이 문의를 보냈어요", 본문은 문의한 밴드 이름. 누르면 문의 채팅방으로 간다
  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onInquiryCreated(InquiryCreatedEvent event) {
    try {
      List<Long> receivers =
          exclude(
              chatBandReader.findLeaderUserIds(List.of(event.targetBandId())),
              event.inquirerUserId());
      // 받을 대표자가 없으면(대표자 탈퇴 등) 닉네임·밴드 이름을 조회하지 않는다
      if (receivers.isEmpty()) {
        return;
      }
      String nickname =
          userRepository
              .findById(event.inquirerUserId())
              .map(User::getNickname)
              .orElse(UNKNOWN_NICKNAME);
      notificationDispatcher.dispatch(
          new NotificationCommand(
              NotificationType.INQUIRY_RECEIVED,
              receivers,
              nickname + "님이 문의를 보냈어요",
              bandName(event.inquirerBandId()),
              NotificationTargetType.CHAT_ROOM,
              event.roomId()));
    } catch (RuntimeException e) {
      log.error("새 문의 알림을 보내지 못했습니다. roomId={}", event.roomId(), e);
    }
  }

  // "{공연명} 합동 공연에 함께하게 됐어요". 누르면 공연으로 간다
  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onTeamJoined(ConcertTeamJoinedEvent event) {
    try {
      List<Long> receivers =
          exclude(
              chatBandReader.findMemberUserIds(List.of(event.bandId())), event.acceptedByUserId());
      if (receivers.isEmpty()) {
        return;
      }
      concertRepository
          .findWithoutLockByIdAndDeletedAtIsNull(event.concertId())
          .ifPresent(
              concert ->
                  notificationDispatcher.dispatch(
                      new NotificationCommand(
                          NotificationType.CONCERT_INVITED,
                          receivers,
                          concert.getTitle() + " 합동 공연에 함께하게 됐어요",
                          null,
                          NotificationTargetType.CONCERT,
                          concert.getId())));
    } catch (RuntimeException e) {
      log.error("합류 알림을 보내지 못했습니다. concertId={}, bandId={}", event.concertId(), event.bandId(), e);
    }
  }

  // "{밴드명} 대표자 권한을 위임받았어요". 누르면 밴드 화면으로 간다
  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onLeaderDelegated(BandLeaderDelegatedEvent event) {
    try {
      String bandName = bandName(event.bandId());
      if (bandName == null) {
        return;
      }
      notificationDispatcher.dispatch(
          new NotificationCommand(
              NotificationType.LEADER_DELEGATED,
              List.of(event.newLeaderUserId()),
              bandName + " 대표자 권한을 위임받았어요",
              null,
              NotificationTargetType.BAND,
              event.bandId()));
    } catch (RuntimeException e) {
      log.error(
          "대표자 위임 알림을 보내지 못했습니다. bandId={}, newLeaderUserId={}",
          event.bandId(),
          event.newLeaderUserId(),
          e);
    }
  }

  private String bandName(Long bandId) {
    ChatBandSummary band = chatBandReader.findSummaries(List.of(bandId)).get(bandId);
    return band == null ? null : band.name();
  }

  private static List<Long> exclude(Collection<Long> userIds, Long actorUserId) {
    return userIds.stream().filter(id -> !id.equals(actorUserId)).toList();
  }
}
