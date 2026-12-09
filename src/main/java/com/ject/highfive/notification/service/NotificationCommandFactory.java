package com.ject.highfive.notification.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.service.BookingCanceledEvent;
import com.ject.highfive.chat.service.ConcertTeamJoinedEvent;
import com.ject.highfive.chat.service.InquiryCreatedEvent;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertDeletedEvent;
import com.ject.highfive.concert.service.ConcertInfoUpdatedEvent;
import com.ject.highfive.concert.service.ConcertTeamRemovedEvent;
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
import java.util.ArrayList;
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
  private final BandRepository bandRepository;
  private final BookingRepository bookingRepository;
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

  // 참여 팀 멤버 전원에게 "{공연명} 공연 정보가 바뀌었어요" (#11, #57). 수정한 사람은 뺀다.
  // 날짜·시간·장소·대관비가 바뀌었을 때만 이벤트가 온다
  public Optional<NotificationCommand> concertInfoUpdated(ConcertInfoUpdatedEvent event) {
    return concert(event.concertId())
        .flatMap(
            concert ->
                command(
                    NotificationType.CONCERT_INFO_UPDATED,
                    exclude(
                        recipientFinder.audience(event.concertId(), FeedVisibility.ALL, Set.of()),
                        event.updatedByUserId()),
                    concert.getTitle() + " 공연 정보가 바뀌었어요",
                    null,
                    NotificationTargetType.CONCERT,
                    concert.getId()));
  }

  // 주최 대표자에게 "{공연명} 신청자에게 변경 사항을 알려 주세요" (#24). 날짜·시간·장소가 바뀌었고
  // 취소되지 않은 티켓 신청이 있을 때만. 주최자가 신청자에게 알릴 의무를 돕는 안내라 본인이 고쳤어도 보낸다
  public Optional<NotificationCommand> applicantsReminder(ConcertInfoUpdatedEvent event) {
    if (!event.scheduleOrPlaceChanged()) {
      return Optional.empty();
    }
    return concert(event.concertId())
        .filter(this::hasActiveBookings)
        .flatMap(
            concert ->
                command(
                    NotificationType.NOTIFY_APPLICANTS_REMINDER,
                    receivers(recipientFinder.bandLeader(concert.getHostBandId())),
                    concert.getTitle() + " 신청자에게 변경 사항을 알려 주세요",
                    null,
                    NotificationTargetType.CONCERT,
                    concert.getId()));
  }

  // 합류한 밴드의 멤버 전원에게 "{공연명} 합동 공연에 함께하게 됐어요" (#21, #57). 수락한 사람은 뺀다
  public Optional<NotificationCommand> teamJoined(ConcertTeamJoinedEvent event) {
    return concert(event.concertId())
        .flatMap(
            concert ->
                command(
                    NotificationType.CONCERT_INVITED,
                    exclude(recipientFinder.bandMembers(event.bandId()), event.acceptedByUserId()),
                    concert.getTitle() + " 합동 공연에 함께하게 됐어요",
                    null,
                    NotificationTargetType.CONCERT,
                    concert.getId()));
  }

  // 내보내진 밴드의 멤버 전원에게 "{공연명} 참여 팀에서 빠졌어요" (#24). 이제 공연을 볼 수 없으므로
  // 누르면 밴드 화면으로 간다
  public Optional<NotificationCommand> teamRemoved(ConcertTeamRemovedEvent event) {
    return concert(event.concertId())
        .flatMap(
            concert ->
                command(
                    NotificationType.CONCERT_TEAM_REMOVED,
                    exclude(recipientFinder.bandMembers(event.bandId()), event.removedByUserId()),
                    concert.getTitle() + " 참여 팀에서 빠졌어요",
                    null,
                    NotificationTargetType.BAND,
                    event.bandId()));
  }

  // 문의를 받은 밴드의 대표자에게 "{닉네임}님이 문의를 보냈어요" (#57, #59). 본문은 문의한 밴드 이름.
  // 문의 채팅방이 처음 생길 때 한 번만 온다
  public Optional<NotificationCommand> inquiryReceived(InquiryCreatedEvent event) {
    // 받을 대표자가 없으면(대표자 탈퇴 등) 닉네임·밴드 이름을 조회하지 않는다
    List<Long> receivers =
        exclude(
            receivers(recipientFinder.bandLeader(event.targetBandId())), event.inquirerUserId());
    if (receivers.isEmpty()) {
      return Optional.empty();
    }
    String nickname =
        userRepository
            .findById(event.inquirerUserId())
            .map(User::getNickname)
            .orElse(UNKNOWN_NICKNAME);
    String inquirerBandName =
        bandRepository.findById(event.inquirerBandId()).map(Band::getName).orElse(null);
    return command(
        NotificationType.INQUIRY_RECEIVED,
        receivers,
        nickname + "님이 문의를 보냈어요",
        inquirerBandName,
        NotificationTargetType.CHAT_ROOM,
        event.roomId());
  }

  // 주최 대표자·계좌 주인에게 (#42, #57). 기획 기준: 입금 후 취소(환불 필요)와 입금 대기 중 취소
  // (입금 확인 필요)는 "환불 요청이 들어왔어요", 처리할 것이 없는 취소(무료·현장·미입금 취소 완료)는
  // "티켓 신청이 취소됐어요". 같은 사람이면 한 번만 보낸다
  public Optional<NotificationCommand> bookingCanceled(BookingCanceledEvent event) {
    // 취소 상태가 늘어나도 환불 요청으로 잘못 분류되지 않게 환불 요청 대상을 직접 적는다
    boolean refund =
        event.cancelState() == BookingCancelState.REFUND_NEEDED
            || event.cancelState() == BookingCancelState.PAYMENT_CHECK_NEEDED;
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

  private boolean hasActiveBookings(Concert concert) {
    return ticketPageRepository
        .findByConcertIdAndDeactivatedAtIsNull(concert.getId())
        .map(
            page ->
                bookingRepository.existsByTicketPageIdAndStatusNot(
                    page.getId(), BookingStatus.CANCELED))
        .orElse(false);
  }

  private static List<Long> receivers(Long userId) {
    List<Long> receivers = new ArrayList<>();
    if (userId != null) {
      receivers.add(userId);
    }
    return receivers;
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
