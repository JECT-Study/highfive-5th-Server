package com.ject.highfive.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandTeamService;
import com.ject.highfive.notification.entity.DevicePlatform;
import com.ject.highfive.notification.entity.DeviceToken;
import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.notification.repository.DeviceTokenRepository;
import com.ject.highfive.notification.repository.NotificationRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserRestriction;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.repository.UserRestrictionRepository;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// 알림 저장·푸시 대상 고르기와 대표자 위임 알림을 확인한다.
// 테스트 설정은 알림을 같은 스레드에서 처리하므로(notification.async.enabled=false) 바로 결과를 볼 수 있다
@SpringBootTest
class NotificationDispatchTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final LocalDateTime JOINED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);

  @Autowired NotificationDispatcher notificationDispatcher;
  @Autowired BandTeamService bandTeamService;
  @Autowired UserRepository userRepository;
  @Autowired UserRestrictionRepository userRestrictionRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired DeviceTokenRepository deviceTokenRepository;
  @Autowired NotificationRepository notificationRepository;
  @MockitoBean PushSender pushSender;

  // 닉네임은 UNIQUE이고 테스트끼리 H2 DB를 공유하므로 이 클래스만 쓰는 접두어를 쓴다
  private User newUser() {
    User user = User.signUp();
    user.updateProfile("알림발송" + SEQUENCE.incrementAndGet(), null);
    return userRepository.save(user);
  }

  private DeviceToken deviceOf(User user) {
    return deviceTokenRepository.save(
        DeviceToken.builder()
            .userId(user.getId())
            .platform(DevicePlatform.ANDROID)
            .token("fcm-" + UUID.randomUUID())
            .lastUsedAt(JOINED_AT)
            .build());
  }

  private List<Notification> notificationsOf(User user) {
    return notificationRepository
        .findByReceiverUserIdOrderByCreatedAtDescIdDesc(user.getId(), PageRequest.of(0, 10))
        .getContent();
  }

  private static NotificationCommand command(NotificationType type, User... receivers) {
    return new NotificationCommand(
        type,
        Arrays.stream(receivers).map(User::getId).toList(),
        "제목",
        "내용",
        NotificationTargetType.CONCERT,
        30L);
  }

  private List<PushMessage> sentPushes() {
    ArgumentCaptor<List<PushMessage>> captor = ArgumentCaptor.captor();
    verify(pushSender).send(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("대표자를 위임하면 새 대표자에게 알림을 쌓고 푸시를 보낸다")
  void notifiesNewLeader() {
    User leader = newUser();
    User member = newUser();
    Band band = bandRepository.save(BandFixture.band("위임알림 밴드"));
    bandMemberRepository.save(BandMember.leader(band, leader, JOINED_AT));
    bandMemberRepository.save(BandMember.member(band, member, JOINED_AT));
    final DeviceToken device = deviceOf(member);

    bandTeamService.delegateLeader(leader.getId(), band.getId(), member.getId());

    Notification notification = notificationsOf(member).get(0);
    assertThat(notification.getType()).isEqualTo(NotificationType.LEADER_DELEGATED);
    assertThat(notification.getTitle()).isEqualTo("위임알림 밴드 대표자 권한을 위임받았어요");
    assertThat(notification.getTargetType()).isEqualTo(NotificationTargetType.BAND);
    assertThat(notification.getTargetId()).isEqualTo(band.getId());
    assertThat(notificationsOf(leader)).isEmpty();

    PushMessage push = sentPushes().get(0);
    assertThat(push.token()).isEqualTo(device.getToken());
    assertThat(push.title()).isEqualTo(notification.getTitle());
    assertThat(push.data())
        .containsEntry("type", "LEADER_DELEGATED")
        .containsEntry("notificationId", String.valueOf(notification.getId()))
        .containsEntry("targetType", "BAND")
        .containsEntry("targetId", String.valueOf(band.getId()));
  }

  @Test
  @DisplayName("토글을 끈 사람은 알림 페이지에만 쌓이고 켠 사람에게만 푸시를 보낸다")
  void pushesOnlyToToggleOn() {
    User on = newUser();
    User off = newUser();
    off.updateNotificationSettings(true, true, false, true);
    userRepository.save(off);
    final DeviceToken onDevice = deviceOf(on);
    deviceOf(off);

    notificationDispatcher.dispatch(command(NotificationType.NOTICE_POSTED, on, off));

    assertThat(notificationsOf(on)).hasSize(1);
    assertThat(notificationsOf(off)).hasSize(1);
    assertThat(sentPushes()).extracting(PushMessage::token).containsExactly(onDevice.getToken());
  }

  @Test
  @DisplayName("댓글 알림은 푸시 없이 알림 페이지에만 쌓는다")
  void commentHasNoPush() {
    User receiver = newUser();
    deviceOf(receiver);

    notificationDispatcher.dispatch(command(NotificationType.COMMENT_POSTED, receiver));

    assertThat(notificationsOf(receiver)).hasSize(1);
    verify(pushSender, never()).send(any());
  }

  @Test
  @DisplayName("탈퇴 회원에게는 알림을 쌓지도 푸시를 보내지도 않는다")
  void skipsWithdrawnUser() {
    User withdrawn = newUser();
    withdrawn.withdraw(JOINED_AT);
    userRepository.save(withdrawn);

    notificationDispatcher.dispatch(command(NotificationType.TICKET_CANCELED, withdrawn));

    assertThat(notificationsOf(withdrawn)).isEmpty();
    verify(pushSender, never()).send(any());
  }

  @Test
  @DisplayName("이동 대상 id가 없으면 푸시 data에 대상 키를 넣지 않는다 (\"null\" 문자열을 보내지 않는다)")
  void omitsTargetWithoutId() {
    User receiver = newUser();
    deviceOf(receiver);

    notificationDispatcher.dispatch(
        new NotificationCommand(
            NotificationType.TICKET_CANCELED,
            List.of(receiver.getId()),
            "제목",
            null,
            NotificationTargetType.TICKET_APPLICATION,
            null));

    assertThat(sentPushes().get(0).data())
        .containsKeys("type", "notificationId")
        .doesNotContainKeys("targetType", "targetId");
  }

  @Test
  @DisplayName("기기 토큰이 없으면 알림만 쌓고 푸시는 보내지 않는다")
  void noDeviceNoPush() {
    User receiver = newUser();

    notificationDispatcher.dispatch(command(NotificationType.TICKET_CANCELED, receiver));

    assertThat(notificationsOf(receiver)).hasSize(1);
    verify(pushSender, never()).send(any());
  }

  @Test
  @DisplayName("이용 제한 중인 회원은 FCM 푸시 발송 대상에서 제외하고 정상·만료 회원에게만 푸시를 보낸다")
  void excludesRestrictedUserFromPush() {
    User normal = newUser();
    User restricted = newUser();
    User expired = newUser();
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(restricted.getId())
            .reason("이용 제한")
            .restrictedUntil(LocalDateTime.of(2099, 12, 31, 23, 59, 59))
            .build());
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(expired.getId())
            .reason("만료 제한")
            .restrictedUntil(LocalDateTime.of(2020, 1, 1, 0, 0))
            .build());
    final DeviceToken normalDevice = deviceOf(normal);
    deviceOf(restricted);
    final DeviceToken expiredDevice = deviceOf(expired);

    notificationDispatcher.dispatch(
        command(NotificationType.NOTICE_POSTED, normal, restricted, expired));

    assertThat(notificationsOf(restricted)).hasSize(1);
    assertThat(sentPushes())
        .extracting(PushMessage::token)
        .containsExactlyInAnyOrder(normalDevice.getToken(), expiredDevice.getToken());
  }
}
