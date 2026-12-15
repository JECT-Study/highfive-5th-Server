package com.ject.highfive.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.chat.dto.BandInquiryCreateRequest;
import com.ject.highfive.chat.dto.ChatMessageSendRequest;
import com.ject.highfive.chat.dto.InquiryCreateRequest;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.notification.entity.DevicePlatform;
import com.ject.highfive.notification.entity.DeviceToken;
import com.ject.highfive.notification.repository.DeviceTokenRepository;
import com.ject.highfive.notification.repository.NotificationRepository;
import com.ject.highfive.notification.service.PushMessage;
import com.ject.highfive.notification.service.PushSender;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.ChatParticipants;
import com.ject.highfive.support.RecruitPostFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

// 새 메시지 푸시 (#19, #22, #30, #57). 커밋 뒤 이벤트를 받아야 하므로 테스트에 트랜잭션을 걸지 않는다.
// 테스트 설정은 알림을 같은 스레드에서 처리하므로(notification.async.enabled=false) 바로 결과를 볼 수 있다
@SpringBootTest
class ChatMessagePushTest {

  @Autowired ChatRoomService chatRoomService;
  @Autowired ChatMessageService chatMessageService;
  @Autowired ChatRoomUserStateService chatRoomUserStateService;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired DeviceTokenRepository deviceTokenRepository;
  @Autowired NotificationRepository notificationRepository;
  @MockitoBean PushSender pushSender;
  @Autowired ChatBlockService chatBlockService;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired ChatInquiryAnswerService chatInquiryAnswerService;
  @Autowired Clock clock;

  private ChatParticipants participants;
  private Long roomId;

  @BeforeEach
  void setUp() {
    participants = ChatParticipants.create(userRepository, bandRepository, bandMemberRepository);
    // 밴드 프로필 문의방: 공고 없이 두 밴드의 방이 바로 생긴다
    roomId =
        chatRoomService
            .createBandInquiry(
                participants.inquirerUser(),
                new BandInquiryCreateRequest(participants.hostBand(), participants.inquirerBand()))
            .chatRoomId();
    Stream.of(participants.hostUser(), participants.inquirerUser(), participants.inquirerMember())
        .forEach(this::registerDevice);
    // 방을 만들 때 가는 문의 알림은 이 테스트에서 보지 않는다
    clearInvocations(pushSender);
  }

  private void registerDevice(Long userId) {
    deviceTokenRepository.save(
        DeviceToken.builder()
            .userId(userId)
            .platform(DevicePlatform.ANDROID)
            .token("fcm-" + UUID.randomUUID())
            .lastUsedAt(LocalDateTime.now())
            .build());
  }

  private void send(Long userId, String content) {
    chatMessageService.send(roomId, userId, new ChatMessageSendRequest(content, null));
  }

  private List<PushMessage> sentPushes() {
    ArgumentCaptor<List<PushMessage>> captor = ArgumentCaptor.captor();
    verify(pushSender).send(captor.capture());
    return captor.getValue();
  }

  private int notificationCount(Long userId) {
    return notificationRepository
        .findByReceiverUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(0, 100))
        .getContent()
        .size();
  }

  @Test
  @DisplayName("메시지를 보내면 상대 밴드 대표자에게만 푸시가 간다. 제목은 보낸 밴드 이름, 누르면 채팅방으로")
  void pushToCounterpartLeader() {
    send(participants.inquirerUser(), "공연 문의드려요");

    List<PushMessage> pushes = sentPushes();
    String inquirerBandName =
        bandRepository.findById(participants.inquirerBand()).orElseThrow().getName();
    assertThat(pushes).extracting(PushMessage::userId).containsExactly(participants.hostUser());
    PushMessage push = pushes.get(0);
    assertThat(push.title()).isEqualTo(inquirerBandName);
    assertThat(push.body()).isEqualTo("공연 문의드려요");
    assertThat(push.data())
        .containsEntry("type", ChatMessagePushNotifier.PUSH_TYPE)
        .containsEntry("targetType", "CHAT_ROOM")
        .containsEntry("targetId", String.valueOf(roomId));
  }

  @Test
  @DisplayName("팀원은 대표자가 아니므로 새 메시지 푸시를 받지 않는다")
  void memberGetsNoPush() {
    send(participants.hostUser(), "네 안녕하세요");

    assertThat(sentPushes())
        .extracting(PushMessage::userId)
        .containsExactly(participants.inquirerUser());
  }

  @Test
  @DisplayName("이 방의 알림을 끈 대표자에게는 푸시를 보내지 않는다")
  void mutedLeaderGetsNoPush() {
    chatRoomUserStateService.changeMuted(roomId, participants.hostUser(), true);

    send(participants.inquirerUser(), "알림 끈 방");

    verify(pushSender, never()).send(any());
  }

  @Test
  @DisplayName("계정의 채팅 푸시를 끈 대표자에게는 푸시를 보내지 않는다")
  void chatToggleOffGetsNoPush() {
    User host = userRepository.findById(participants.hostUser()).orElseThrow();
    host.updateNotificationSettings(false, true, true, true);
    userRepository.save(host);

    send(participants.inquirerUser(), "채팅 푸시 끔");

    verify(pushSender, never()).send(any());
  }

  @Test
  @DisplayName("새 메시지는 알림 페이지에 쌓지 않는다")
  void notStoredInNotificationPage() {
    int before = notificationCount(participants.hostUser());

    send(participants.inquirerUser(), "알림 페이지에는 안 쌓여요");

    assertThat(notificationCount(participants.hostUser())).isEqualTo(before);
  }

  @Test
  @DisplayName("이 방에서 상대를 차단한 대표자에게는 새 메시지 푸시를 보내지 않는다")
  void blockerGetsNoPush() {
    chatBlockService.block(roomId, participants.hostUser());

    send(participants.inquirerUser(), "차단된 줄 모르고 보내요");

    verify(pushSender, never()).send(any());
  }

  @Test
  @DisplayName("공연 채팅방을 나간 대표자에게는 새 메시지 푸시를 보내지 않는다 (#22)")
  void leftConcertRoomGetsNoPush() {
    // 끝난 공연의 공연 채팅방: 주최 팀 + 문의 → 수락으로 합류한 팀.
    // 끝난 공연은 수락이 막히므로 수락할 때는 미래 공연으로 두고, 방을 만든 뒤에 공연일을 어제로 바꾼다
    Concert concert =
        concertRepository.save(
            Concert.builder()
                .hostBandId(participants.hostBand())
                .createdBy(participants.hostUser())
                .title("지난 합동공연")
                .recruitTeamCount(3)
                .performDate(LocalDate.now(clock).plusDays(30))
                .genres(List.of(Genre.ROCK))
                .build());
    concertTeamRepository.save(
        ConcertTeam.builder()
            .concert(concert)
            .bandId(participants.hostBand())
            .lineupOrder(1)
            .build());
    Long postId = recruitPostRepository.save(RecruitPostFixture.recruitPost(concert)).getId();
    Long inquiryRoomId =
        chatRoomService
            .createInquiry(
                participants.inquirerUser(),
                new InquiryCreateRequest(postId, participants.inquirerBand()))
            .chatRoomId();
    chatInquiryAnswerService.accept(inquiryRoomId, participants.hostUser());
    ReflectionTestUtils.setField(concert, "performDate", LocalDate.now(clock).minusDays(1));
    concertRepository.save(concert);
    Long concertRoomId =
        chatRoomService.getConcertRoom(concert.getId(), participants.hostUser()).chatRoomId();
    chatRoomUserStateService.leave(concertRoomId, participants.inquirerUser());
    // 수락할 때 가는 합류 알림은 이 테스트에서 보지 않는다
    clearInvocations(pushSender);

    chatMessageService.send(
        concertRoomId, participants.hostUser(), new ChatMessageSendRequest("나간 뒤 공지", null));

    // 받을 사람은 보낸 주최자와 나간 문의 밴드 대표자뿐이라 아무에게도 가지 않는다
    verify(pushSender, never()).send(any());
  }
}
