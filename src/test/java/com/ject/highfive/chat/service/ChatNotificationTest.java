package com.ject.highfive.chat.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandTeamService;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.notification.repository.NotificationRepository;
import com.ject.highfive.notification.service.PushSender;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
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

// 채팅 관련 알림(문의·합류·대표자 위임)이 받는 사람·문구·이동 대상대로 알림 페이지에 쌓이는지 확인한다.
// 서비스가 이벤트를 내는지는 ChatApiTest가 본다. 여기서는 이벤트를 트랜잭션 안에서 직접 내고,
// 테스트 설정상 알림을 같은 스레드에서 처리하므로(notification.async.enabled=false) 바로 결과를 본다.
// 주최 밴드(대표 hostLeader, 팀원 hostMember) + 참여 밴드(대표 guestLeader, 팀원 guestMember)
@SpringBootTest
class ChatNotificationTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final LocalDateTime JOINED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);

  @Autowired ApplicationEventPublisher eventPublisher;
  @Autowired TransactionTemplate transactionTemplate;
  @Autowired BandTeamService bandTeamService;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired NotificationRepository notificationRepository;
  @MockitoBean PushSender pushSender;

  User hostLeader;
  User hostMember;
  User guestLeader;
  User guestMember;
  Band hostBand;
  Band guestBand;

  @BeforeEach
  void setUp() {
    hostLeader = newUser();
    hostMember = newUser();
    guestLeader = newUser();
    guestMember = newUser();
    hostBand = bandWith(hostLeader, hostMember);
    guestBand = bandWith(guestLeader, guestMember);
  }

  // 닉네임은 UNIQUE이고 테스트끼리 H2 DB를 공유하므로 이 클래스만 쓰는 접두어를 쓴다
  private User newUser() {
    User user = User.signUp();
    user.updateProfile("채팅알림" + SEQUENCE.incrementAndGet(), null);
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

  @Test
  @DisplayName("새 문의는 문의를 받은 밴드의 대표자에게 보내고, 누르면 문의 채팅방으로 간다")
  void inquiryToTargetBandLeader() {
    Long roomId = 55L;

    publish(
        new InquiryCreatedEvent(roomId, hostBand.getId(), guestBand.getId(), guestLeader.getId()));

    Notification notification = notificationsOf(hostLeader).get(0);
    assertThat(notification.getType()).isEqualTo(NotificationType.INQUIRY_RECEIVED);
    assertThat(notification.getTitle()).isEqualTo(guestLeader.getNickname() + "님이 문의를 보냈어요");
    assertThat(notification.getBody()).isEqualTo(guestBand.getName());
    assertThat(notification.getTargetType()).isEqualTo(NotificationTargetType.CHAT_ROOM);
    assertThat(notification.getTargetId()).isEqualTo(roomId);
    assertThat(notificationsOf(hostMember)).isEmpty();
    assertThat(notificationsOf(guestLeader)).isEmpty();
  }

  @Test
  @DisplayName("공연에 합류한 밴드의 멤버 전원에게 합류 알림을 보내고, 누르면 공연으로 간다")
  void teamJoinedToJoinedBandMembers() {
    Concert concert = concertRepository.save(ConcertFixture.concert(hostBand.getId()));

    publish(new ConcertTeamJoinedEvent(concert.getId(), guestBand.getId(), hostLeader.getId()));

    for (User receiver : List.of(guestLeader, guestMember)) {
      Notification notification = notificationsOf(receiver).get(0);
      assertThat(notification.getType()).isEqualTo(NotificationType.CONCERT_INVITED);
      assertThat(notification.getTitle()).isEqualTo(concert.getTitle() + " 합동 공연에 함께하게 됐어요");
      assertThat(notification.getTargetType()).isEqualTo(NotificationTargetType.CONCERT);
      assertThat(notification.getTargetId()).isEqualTo(concert.getId());
    }
    assertThat(notificationsOf(hostLeader)).isEmpty();
    assertThat(notificationsOf(hostMember)).isEmpty();
  }

  @Test
  @DisplayName("대표자를 위임하면 새 대표자에게 알림을 보내고, 누르면 밴드 화면으로 간다")
  void leaderDelegatedToNewLeader() {
    bandTeamService.delegateLeader(hostLeader.getId(), hostBand.getId(), hostMember.getId());

    Notification notification = notificationsOf(hostMember).get(0);
    assertThat(notification.getType()).isEqualTo(NotificationType.LEADER_DELEGATED);
    assertThat(notification.getTitle()).isEqualTo(hostBand.getName() + " 대표자 권한을 위임받았어요");
    assertThat(notification.getTargetType()).isEqualTo(NotificationTargetType.BAND);
    assertThat(notification.getTargetId()).isEqualTo(hostBand.getId());
    assertThat(notificationsOf(hostLeader)).isEmpty();
  }
}
