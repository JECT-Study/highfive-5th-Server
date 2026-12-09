package com.ject.highfive.notification.service;

import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.service.BookingCanceledEvent;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertDeletedEvent;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.service.FeedCommentCreatedEvent;
import com.ject.highfive.feed.service.FeedNoticePostedEvent;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.schedule.service.ScheduleCreatedEvent;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.AccountOwnerChangedEvent;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 도메인 이벤트를 보낼 알림(받는 사람·문구·이동 대상)으로 바꾼다. 문구는 기획 확정 전 임시안이다.
// 공연이 그사이 삭제됐거나 받을 사람이 없으면 빈 값을 돌려 보내지 않는다
@Component
@RequiredArgsConstructor
public class NotificationCommandFactory {

  private static final String UNKNOWN_NICKNAME = "멤버";

  private final ConcertRepository concertRepository;
  private final TicketPageRepository ticketPageRepository;
  private final UserRepository userRepository;
  private final NotificationRecipientFinder recipientFinder;

  // 지정된 사람에게 "{공연명} 계좌 주인으로 지정됐어요" (#44). 주최 대표자가 자신을 고르면 보내지 않는다
  public Optional<NotificationCommand> accountOwnerAssigned(AccountOwnerChangedEvent event) {
    return concert(event.concertId())
        .flatMap(
            concert ->
                command(
                    NotificationType.ACCOUNT_OWNER_ASSIGNED,
                    exclude(List.of(event.newOwnerUserId()), event.changedByUserId()),
                    concert.getTitle() + " 계좌 주인으로 지정됐어요",
                    null,
                    NotificationTargetType.CONCERT,
                    concert.getId()));
  }

  // 공지를 볼 수 있는 멤버에게 "{공연명} 새 공지가 올라왔어요" (#57, #59). 작성자는 뺀다
  public Optional<NotificationCommand> noticePosted(FeedNoticePostedEvent event) {
    return concert(event.concertId())
        .flatMap(
            concert ->
                command(
                    NotificationType.NOTICE_POSTED,
                    exclude(
                        recipientFinder.audience(
                            event.concertId(), event.visibility(), event.bandIds()),
                        event.authorUserId()),
                    concert.getTitle() + " 새 공지가 올라왔어요",
                    event.title(),
                    NotificationTargetType.CONCERT,
                    concert.getId()));
  }

  // 글 작성자에게 "{닉네임}님이 내 글에 댓글을 남겼어요" (#59). 내 글에 내가 단 댓글,
  // 작성자가 팀을 나가 글을 더 볼 수 없으면 보내지 않는다. 알림 페이지에만 쌓인다(푸시 없음)
  public Optional<NotificationCommand> commentPosted(FeedCommentCreatedEvent event) {
    if (event.postAuthorUserId().equals(event.commenterUserId())
        || !recipientFinder.canSee(
            event.concertId(), event.postAuthorUserId(), event.visibility(), event.bandIds())) {
      return Optional.empty();
    }
    String nickname =
        userRepository
            .findById(event.commenterUserId())
            .map(User::getNickname)
            .orElse(UNKNOWN_NICKNAME);
    return concert(event.concertId())
        .flatMap(
            concert ->
                command(
                    NotificationType.COMMENT_POSTED,
                    List.of(event.postAuthorUserId()),
                    nickname + "님이 내 글에 댓글을 남겼어요",
                    concert.getTitle(),
                    NotificationTargetType.CONCERT,
                    concert.getId()));
  }

  // 일정을 볼 수 있는 멤버에게 "{공연명} 새 일정이 등록됐어요" (#59). 등록한 사람은 뺀다
  public Optional<NotificationCommand> scheduleCreated(ScheduleCreatedEvent event) {
    return concert(event.concertId())
        .flatMap(
            concert ->
                command(
                    NotificationType.SCHEDULE_CREATED,
                    exclude(
                        recipientFinder.audience(
                            event.concertId(), event.visibility(), event.bandIds()),
                        event.authorUserId()),
                    concert.getTitle() + " 새 일정이 등록됐어요",
                    event.title(),
                    NotificationTargetType.CONCERT,
                    concert.getId()));
  }

  // 참여 팀 멤버 전원에게 "{공연명} 공연이 삭제됐어요" (#57). 삭제한 사람은 뺀다.
  // 공연이 이미 삭제돼 눌러서 갈 곳이 없으므로 이동 대상은 없다
  public Optional<NotificationCommand> concertDeleted(ConcertDeletedEvent event) {
    return command(
        NotificationType.CONCERT_DELETED,
        exclude(
            recipientFinder.audience(event.concertId(), FeedVisibility.ALL, Set.of()),
            event.deletedByUserId()),
        event.title() + " 공연이 삭제됐어요",
        null,
        null,
        null);
  }

  // 주최 대표자·계좌 주인에게 (#42, #57). 입금 후 취소(환불 필요)면 "환불 요청이 들어왔어요",
  // 입금 전·무료·현장 취소면 "티켓 신청이 취소됐어요". 같은 사람이면 한 번만 보낸다
  public Optional<NotificationCommand> bookingCanceled(BookingCanceledEvent event) {
    boolean refund = event.cancelState() == BookingCancelState.REFUND_NEEDED;
    return ticketPageRepository
        .findById(event.ticketPageId())
        .flatMap(
            page ->
                concert(page.getConcertId())
                    .flatMap(
                        concert ->
                            command(
                                refund
                                    ? NotificationType.REFUND_REQUESTED
                                    : NotificationType.TICKET_CANCELED,
                                List.copyOf(
                                    recipientFinder.ticketManagers(page, concert.getHostBandId())),
                                concert.getTitle() + (refund ? " 환불 요청이 들어왔어요" : " 티켓 신청이 취소됐어요"),
                                null,
                                NotificationTargetType.TICKET_APPLICATION,
                                event.bookingId())));
  }

  private Optional<Concert> concert(Long concertId) {
    return concertRepository.findWithoutLockByIdAndDeletedAtIsNull(concertId);
  }

  private static List<Long> exclude(Collection<Long> userIds, Long actorUserId) {
    return userIds.stream().filter(id -> !id.equals(actorUserId)).toList();
  }

  private static Optional<NotificationCommand> command(
      NotificationType type,
      List<Long> receiverUserIds,
      String title,
      String body,
      NotificationTargetType targetType,
      Long targetId) {
    if (receiverUserIds.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(
        new NotificationCommand(type, receiverUserIds, title, body, targetType, targetId));
  }
}
