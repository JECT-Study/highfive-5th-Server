package com.ject.highfive.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.service.BookingCanceledEvent;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.service.ConcertDeletedEvent;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.service.FeedCommentCreatedEvent;
import com.ject.highfive.feed.service.FeedNoticePostedEvent;
import com.ject.highfive.notification.entity.DevicePlatform;
import com.ject.highfive.notification.entity.DeviceToken;
import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.notification.repository.DeviceTokenRepository;
import com.ject.highfive.notification.repository.NotificationRepository;
import com.ject.highfive.schedule.service.ScheduleCreatedEvent;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.AccountOwnerChangedEvent;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

// 다른 도메인 이벤트가 커밋된 뒤 받는 사람·문구·이동 대상대로 알림 페이지에 쌓이는지 확인한다.
// 서비스가 이벤트를 내는지는 각 서비스 테스트가 본다. 여기서는 이벤트를 트랜잭션 안에서 직접 내고,
// 테스트 설정상 알림을 같은 스레드에서 처리하므로(notification.async.enabled=false) 바로 결과를 본다.
// 공연: 주최 밴드(대표 hostLeader, 팀원 hostMember) + 참여 밴드(대표 guestLeader, 팀원 guestMember)
@SpringBootTest
class NotificationTriggerTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final LocalDateTime JOINED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
  private static final String CONCERT_TITLE = "겨울 합동공연";
  private static final Long BOOKING_ID = 777L;

  @Autowired ApplicationEventPublisher eventPublisher;
  @Autowired TransactionTemplate transactionTemplate;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired TicketPageRepository ticketPageRepository;
  @Autowired NotificationRepository notificationRepository;
  @Autowired DeviceTokenRepository deviceTokenRepository;
  @MockitoBean PushSender pushSender;

  User hostLeader;
  User hostMember;
  User guestLeader;
  User guestMember;
  Band hostBand;
  Band guestBand;
  Concert concert;
  ConcertTeam guestTeam;

  @BeforeEach
  void setUp() {
    hostLeader = newUser();
    hostMember = newUser();
    guestLeader = newUser();
    guestMember = newUser();
    hostBand = bandWith(hostLeader, hostMember);
    guestBand = bandWith(guestLeader, guestMember);
    concert = concertRepository.save(ConcertFixture.concert(hostBand.getId()));
    concertTeamRepository.save(
        ConcertTeam.builder().concert(concert).bandId(hostBand.getId()).build());
    guestTeam =
        concertTeamRepository.save(
            ConcertTeam.builder().concert(concert).bandId(guestBand.getId()).build());
  }

  // 닉네임은 UNIQUE이고 테스트끼리 H2 DB를 공유하므로 이 클래스만 쓰는 접두어를 쓴다
  private User newUser() {
    User user = User.signUp();
    user.updateProfile("알림연결" + SEQUENCE.incrementAndGet(), null);
    return userRepository.save(user);
  }

  private Band bandWith(User leader, User member) {
    Band band = bandRepository.save(BandFixture.band());
    bandMemberRepository.save(BandMember.leader(band, leader, JOINED_AT));
    bandMemberRepository.save(BandMember.member(band, member, JOINED_AT));
    return band;
  }

  // 서비스처럼 트랜잭션 안에서 내야 커밋 후(AFTER_COMMIT) 리스너가 받는다
  private void publish(Object event) {
    transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(event));
  }

  private List<Notification> notificationsOf(User user) {
    return notificationRepository
        .findByReceiverUserIdOrderByCreatedAtDescIdDesc(user.getId(), PageRequest.of(0, 10))
        .getContent();
  }

  private TicketPage ticketPage(Long accountOwnerUserId) {
    TicketPage page = TicketPageFixture.ticketPage(concert.getId());
    if (accountOwnerUserId != null) {
      page.changeAccountOwner(accountOwnerUserId);
    }
    return ticketPageRepository.save(page);
  }

  @Test
  @DisplayName("전체 공개 공지는 참여 팀 멤버 전원에게, 작성자는 빼고 보낸다")
  void noticeToAllParticipants() {
    publish(
        new FeedNoticePostedEvent(
            concert.getId(),
            1L,
            hostMember.getId(),
            "리허설 장소 공지",
            FeedVisibility.ALL,
            Set.of(hostBand.getId())));

    for (User receiver : List.of(hostLeader, guestLeader, guestMember)) {
      Notification notification = notificationsOf(receiver).get(0);
      assertThat(notification.getType()).isEqualTo(NotificationType.NOTICE_POSTED);
      assertThat(notification.getTitle()).isEqualTo(CONCERT_TITLE + " 새 공지가 올라왔어요");
      assertThat(notification.getBody()).isEqualTo("리허설 장소 공지");
      assertThat(notification.getTargetType()).isEqualTo(NotificationTargetType.CONCERT);
      assertThat(notification.getTargetId()).isEqualTo(concert.getId());
    }
    assertThat(notificationsOf(hostMember)).isEmpty();
  }

  @Test
  @DisplayName("두 참여 팀에 모두 속한 사람도 공지 알림은 한 건만 받는다")
  void memberOfTwoTeamsGetsOneNotice() {
    User both = newUser();
    bandMemberRepository.save(BandMember.member(hostBand, both, JOINED_AT));
    bandMemberRepository.save(BandMember.member(guestBand, both, JOINED_AT));

    publish(
        new FeedNoticePostedEvent(
            concert.getId(),
            1L,
            hostLeader.getId(),
            "공지",
            FeedVisibility.ALL,
            Set.of(hostBand.getId())));

    assertThat(notificationsOf(both)).hasSize(1);
  }

  @Test
  @DisplayName("팀 공개 일정은 고른 밴드의 멤버에게만, 등록한 사람은 빼고 보낸다")
  void scheduleToChosenBandOnly() {
    publish(
        new ScheduleCreatedEvent(
            concert.getId(),
            2L,
            guestLeader.getId(),
            "1차 합주",
            FeedVisibility.TEAM,
            Set.of(guestBand.getId())));

    Notification notification = notificationsOf(guestMember).get(0);
    assertThat(notification.getType()).isEqualTo(NotificationType.SCHEDULE_CREATED);
    assertThat(notification.getTitle()).isEqualTo(CONCERT_TITLE + " 새 일정이 등록됐어요");
    assertThat(notification.getBody()).isEqualTo("1차 합주");
    assertThat(notificationsOf(guestLeader)).isEmpty();
    assertThat(notificationsOf(hostLeader)).isEmpty();
    assertThat(notificationsOf(hostMember)).isEmpty();
  }

  @Test
  @DisplayName("공연에서 빠진 팀의 멤버는 전체 공개 공지 알림을 받지 않는다")
  void leftTeamGetsNoNotice() {
    guestTeam.leave();
    concertTeamRepository.save(guestTeam);

    publish(
        new FeedNoticePostedEvent(
            concert.getId(),
            1L,
            hostLeader.getId(),
            "공지",
            FeedVisibility.ALL,
            Set.of(hostBand.getId())));

    assertThat(notificationsOf(hostMember)).hasSize(1);
    assertThat(notificationsOf(guestLeader)).isEmpty();
    assertThat(notificationsOf(guestMember)).isEmpty();
  }

  @Test
  @DisplayName("댓글이 달리면 글 작성자에게 댓글 단 사람 닉네임으로 보낸다. 내 글에 단 내 댓글은 보내지 않는다")
  void commentToPostAuthor() {
    deviceTokenRepository.save(
        DeviceToken.builder()
            .userId(hostLeader.getId())
            .platform(DevicePlatform.ANDROID)
            .token("fcm-" + UUID.randomUUID())
            .lastUsedAt(JOINED_AT)
            .build());
    publish(
        new FeedCommentCreatedEvent(
            concert.getId(),
            1L,
            hostLeader.getId(),
            guestMember.getId(),
            FeedVisibility.ALL,
            Set.of(hostBand.getId())));
    publish(
        new FeedCommentCreatedEvent(
            concert.getId(),
            1L,
            hostLeader.getId(),
            hostLeader.getId(),
            FeedVisibility.ALL,
            Set.of(hostBand.getId())));

    List<Notification> notifications = notificationsOf(hostLeader);
    assertThat(notifications).hasSize(1);
    assertThat(notifications.get(0).getType()).isEqualTo(NotificationType.COMMENT_POSTED);
    assertThat(notifications.get(0).getTitle())
        .isEqualTo(guestMember.getNickname() + "님이 내 글에 댓글을 남겼어요");
    assertThat(notifications.get(0).getBody()).isEqualTo(CONCERT_TITLE);
    assertThat(notificationsOf(guestMember)).isEmpty();
    // 기기 토큰이 있어도 댓글 알림은 푸시하지 않는다
    verify(pushSender, never()).send(any());
  }

  @Test
  @DisplayName("댓글 단 사람의 닉네임이 없으면 \"멤버\"로 표시한다")
  void commenterWithoutNicknameShownAsMember() {
    User noNickname = userRepository.save(User.signUp());

    publish(
        new FeedCommentCreatedEvent(
            concert.getId(),
            1L,
            hostLeader.getId(),
            noNickname.getId(),
            FeedVisibility.ALL,
            Set.of()));

    assertThat(notificationsOf(hostLeader).get(0).getTitle()).isEqualTo("멤버님이 내 글에 댓글을 남겼어요");
  }

  @Test
  @DisplayName("글 작성자가 팀을 나가 글을 볼 수 없으면 댓글 알림을 보내지 않는다")
  void noCommentNotificationWhenAuthorCannotSeePost() {
    guestTeam.leave();
    concertTeamRepository.save(guestTeam);

    publish(
        new FeedCommentCreatedEvent(
            concert.getId(),
            1L,
            guestLeader.getId(),
            hostLeader.getId(),
            FeedVisibility.ALL,
            Set.of(guestBand.getId())));

    assertThat(notificationsOf(guestLeader)).isEmpty();
  }

  @Test
  @DisplayName("계좌 주인으로 지정된 사람에게 보내고, 주최 대표자가 자신을 고르면 보내지 않는다")
  void accountOwnerAssigned() {
    publish(new AccountOwnerChangedEvent(concert.getId(), guestMember.getId(), hostLeader.getId()));
    publish(new AccountOwnerChangedEvent(concert.getId(), hostLeader.getId(), hostLeader.getId()));

    Notification notification = notificationsOf(guestMember).get(0);
    assertThat(notification.getType()).isEqualTo(NotificationType.ACCOUNT_OWNER_ASSIGNED);
    assertThat(notification.getTitle()).isEqualTo(CONCERT_TITLE + " 계좌 주인으로 지정됐어요");
    assertThat(notification.getTargetType()).isEqualTo(NotificationTargetType.CONCERT);
    assertThat(notificationsOf(hostLeader)).isEmpty();
  }

  @Test
  @DisplayName("입금 전 취소는 주최 대표자와 계좌 주인에게 티켓 취소 알림을 보낸다")
  void canceledBeforePaymentToManagers() {
    TicketPage page = ticketPage(guestMember.getId());

    publish(
        new BookingCanceledEvent(
            BOOKING_ID, page.getId(), BookingCancelState.PAYMENT_CHECK_NEEDED));

    for (User receiver : List.of(hostLeader, guestMember)) {
      Notification notification = notificationsOf(receiver).get(0);
      assertThat(notification.getType()).isEqualTo(NotificationType.TICKET_CANCELED);
      assertThat(notification.getTitle()).isEqualTo(CONCERT_TITLE + " 티켓 신청이 취소됐어요");
      assertThat(notification.getTargetType()).isEqualTo(NotificationTargetType.TICKET_APPLICATION);
      assertThat(notification.getTargetId()).isEqualTo(BOOKING_ID);
    }
    assertThat(notificationsOf(hostMember)).isEmpty();
  }

  @Test
  @DisplayName("입금 후 취소는 환불 요청 알림이고, 계좌 주인이 주최 대표자로 되돌아가면 한 번만 보낸다")
  void refundRequestedOnceWhenOwnerIsHostLeader() {
    // 픽스처의 계좌 주인(회원 1)은 참여 팀 멤버가 아니라 주최 대표자로 본다
    TicketPage page = ticketPage(null);

    publish(new BookingCanceledEvent(BOOKING_ID, page.getId(), BookingCancelState.REFUND_NEEDED));

    List<Notification> notifications = notificationsOf(hostLeader);
    assertThat(notifications).hasSize(1);
    assertThat(notifications.get(0).getType()).isEqualTo(NotificationType.REFUND_REQUESTED);
    assertThat(notifications.get(0).getTitle()).isEqualTo(CONCERT_TITLE + " 환불 요청이 들어왔어요");
  }

  @Test
  @DisplayName("공연 삭제 알림은 삭제된 공연이어도 참여 팀 멤버 전원에게, 삭제한 사람은 빼고 보낸다")
  void concertDeletedToParticipantsExceptDeleter() {
    concert.delete(LocalDateTime.of(2026, 1, 2, 0, 0));
    concertRepository.save(concert);

    publish(new ConcertDeletedEvent(concert.getId(), CONCERT_TITLE, hostLeader.getId()));

    for (User receiver : List.of(hostMember, guestLeader, guestMember)) {
      Notification notification = notificationsOf(receiver).get(0);
      assertThat(notification.getType()).isEqualTo(NotificationType.CONCERT_DELETED);
      assertThat(notification.getTitle()).isEqualTo(CONCERT_TITLE + " 공연이 삭제됐어요");
      assertThat(notification.getTargetType()).isNull();
      assertThat(notification.getTargetId()).isNull();
    }
    assertThat(notificationsOf(hostLeader)).isEmpty();
  }

  @Test
  @DisplayName("삭제된 공연의 알림은 보내지 않는다")
  void deletedConcertSendsNothing() {
    concert.delete(LocalDateTime.of(2026, 1, 2, 0, 0));
    concertRepository.save(concert);

    publish(
        new ScheduleCreatedEvent(
            concert.getId(),
            2L,
            hostLeader.getId(),
            "1차 합주",
            FeedVisibility.ALL,
            Set.of(hostBand.getId())));

    assertThat(notificationsOf(hostMember)).isEmpty();
  }
}
