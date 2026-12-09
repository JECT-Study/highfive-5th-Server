package com.ject.highfive.notification.listener;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandLeaderDelegatedEvent;
import com.ject.highfive.booking.service.BookingCanceledEvent;
import com.ject.highfive.chat.service.ConcertTeamJoinedEvent;
import com.ject.highfive.chat.service.InquiryCreatedEvent;
import com.ject.highfive.concert.service.ConcertDeletedEvent;
import com.ject.highfive.concert.service.ConcertInfoUpdatedEvent;
import com.ject.highfive.concert.service.ConcertTeamRemovedEvent;
import com.ject.highfive.feed.service.FeedCommentCreatedEvent;
import com.ject.highfive.feed.service.FeedNoticePostedEvent;
import com.ject.highfive.notification.config.NotificationAsyncConfig;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.notification.service.NotificationCommand;
import com.ject.highfive.notification.service.NotificationCommandFactory;
import com.ject.highfive.notification.service.NotificationDispatcher;
import com.ject.highfive.schedule.service.ScheduleCreatedEvent;
import com.ject.highfive.ticket.service.AccountOwnerChangedEvent;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 각 도메인의 이벤트를 받아 알림을 보낸다. 본 작업이 롤백되면 알림도 없도록 커밋된 뒤에 받고,
// 본 요청이 기다리지 않도록 알림 스레드에서 처리한다.
// 알림이 실패해도 본 작업은 이미 끝났으므로 기록만 남긴다
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventListener {

  private final NotificationDispatcher notificationDispatcher;
  private final BandRepository bandRepository;
  private final NotificationCommandFactory commandFactory;

  // 새 대표자에게 "{밴드명} 대표자 권한을 위임받았어요". 누르면 밴드 화면으로 간다
  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onLeaderDelegated(BandLeaderDelegatedEvent event) {
    try {
      bandRepository
          .findById(event.bandId())
          .ifPresent(
              band ->
                  notificationDispatcher.dispatch(
                      new NotificationCommand(
                          NotificationType.LEADER_DELEGATED,
                          List.of(event.newLeaderUserId()),
                          band.getName() + " 대표자 권한을 위임받았어요",
                          null,
                          NotificationTargetType.BAND,
                          event.bandId())));
    } catch (RuntimeException e) {
      log.error(
          "대표자 위임 알림을 보내지 못했습니다. bandId={}, newLeaderUserId={}",
          event.bandId(),
          event.newLeaderUserId(),
          e);
    }
  }

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onAccountOwnerChanged(AccountOwnerChangedEvent event) {
    send(event, () -> commandFactory.accountOwnerAssigned(event));
  }

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onNoticePosted(FeedNoticePostedEvent event) {
    send(event, () -> commandFactory.noticePosted(event));
  }

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onCommentCreated(FeedCommentCreatedEvent event) {
    send(event, () -> commandFactory.commentPosted(event));
  }

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onScheduleCreated(ScheduleCreatedEvent event) {
    send(event, () -> commandFactory.scheduleCreated(event));
  }

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onBookingCanceled(BookingCanceledEvent event) {
    send(event, () -> commandFactory.bookingCanceled(event));
  }

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onConcertDeleted(ConcertDeletedEvent event) {
    send(event, () -> commandFactory.concertDeleted(event));
  }

  // 참여 팀 멤버에게 공연 정보 변경 알림, 신청자가 있으면 주최 대표자에게 신청자 안내 리마인드.
  // 둘은 따로 보내 한쪽이 실패해도 다른 쪽은 간다
  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onConcertInfoUpdated(ConcertInfoUpdatedEvent event) {
    send(event, () -> commandFactory.concertInfoUpdated(event));
    send(event, () -> commandFactory.applicantsReminder(event));
  }

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onTeamJoined(ConcertTeamJoinedEvent event) {
    send(event, () -> commandFactory.teamJoined(event));
  }

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onTeamRemoved(ConcertTeamRemovedEvent event) {
    send(event, () -> commandFactory.teamRemoved(event));
  }

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onInquiryCreated(InquiryCreatedEvent event) {
    send(event, () -> commandFactory.inquiryReceived(event));
  }

  // 이벤트 값은 id·상태·공개 범위·글 제목뿐이라 로그에 남겨도 된다(관객 이름·전화번호 없음)
  private void send(Object event, Supplier<Optional<NotificationCommand>> command) {
    try {
      command.get().ifPresent(notificationDispatcher::dispatch);
    } catch (RuntimeException e) {
      log.error("알림을 보내지 못했습니다. event={}", event, e);
    }
  }
}
