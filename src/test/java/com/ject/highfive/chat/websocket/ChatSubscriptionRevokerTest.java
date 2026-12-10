package com.ject.highfive.chat.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.auth.repository.RefreshTokenRepository;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandTeamService;
import com.ject.highfive.chat.dto.ChatMessageSendRequest;
import com.ject.highfive.chat.dto.InquiryCreateRequest;
import com.ject.highfive.chat.service.ChatInquiryAnswerService;
import com.ject.highfive.chat.service.ChatMessageService;
import com.ject.highfive.chat.service.ChatRoomService;
import com.ject.highfive.chat.service.ChatRoomUserStateService;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.service.ConcertService;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.ChatParticipants;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.RecruitPostFixture;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.service.UserWithdrawalService;
import java.lang.reflect.Type;
import java.time.LocalDateTime;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

// 공연에서 빠진 팀 멤버가 이미 맺은 구독으로 메시지를 계속 받지 않는지 실제 STOMP 연결로 확인한다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ChatSubscriptionRevokerTest {

  private static final long TIMEOUT_SECONDS = 5;
  // 메시지가 오지 않음을 확인할 때 기다리는 시간
  private static final long QUIET_MILLIS = 1_000;

  @Value("${local.server.port}")
  int port;

  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired ConcertRepository concertRepository;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired ChatRoomService chatRoomService;
  @Autowired ChatMessageService chatMessageService;
  @Autowired ChatInquiryAnswerService chatInquiryAnswerService;
  @Autowired ConcertService concertService;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired BandTeamService bandTeamService;
  @Autowired UserWithdrawalService userWithdrawalService;
  // 탈퇴는 Redis의 로그인 토큰을 지운다. 테스트 환경에는 Redis가 없어 가짜로 바꾼다
  @MockitoBean RefreshTokenRepository refreshTokenRepository;
  @Autowired ChatRoomUserStateService chatRoomUserStateService;
  @Autowired SimpMessagingTemplate messagingTemplate;

  private WebSocketStompClient stompClient;
  private ChatParticipants participants;
  private Long concertId;
  private Long roomId;
  private Long inquiryRoomId;

  @BeforeEach
  void setUp() {
    participants = ChatParticipants.create(userRepository, bandRepository, bandMemberRepository);
    Concert concert = concertRepository.save(ConcertFixture.concert(participants.hostBand()));
    concertId = concert.getId();
    // 주최 밴드도 JOINED 참여 팀이어야 공연 채팅방 참여자로 계산된다
    concertTeamRepository.save(
        ConcertTeam.builder()
            .concert(concert)
            .bandId(participants.hostBand())
            .lineupOrder(1)
            .build());
    Long postId = recruitPostRepository.save(RecruitPostFixture.recruitPost(concert)).getId();

    inquiryRoomId =
        chatRoomService
            .createInquiry(
                participants.inquirerUser(),
                new InquiryCreateRequest(postId, participants.inquirerBand()))
            .chatRoomId();
    // 수락하면 문의 밴드가 참여 팀이 되고 공연 채팅방이 열린다
    chatInquiryAnswerService.accept(inquiryRoomId, participants.hostUser());
    roomId = chatRoomService.getConcertRoom(concertId, participants.hostUser()).chatRoomId();

    stompClient = new WebSocketStompClient(new StandardWebSocketClient());
    // 서버는 application/json으로 보낸다. 내용 형식과 상관없이 문자열로 받는다
    stompClient.setMessageConverter(
        new StringMessageConverter() {
          @Override
          protected boolean supportsMimeType(MessageHeaders headers) {
            return true;
          }
        });
  }

  @AfterEach
  void tearDown() {
    stompClient.stop();
  }

  private StompSession connect(Long userId) throws Exception {
    StompHeaders connectHeaders = new StompHeaders();
    connectHeaders.add("Authorization", "Bearer " + jwtTokenProvider.createAccessToken(userId));
    return stompClient
        .connectAsync(
            "ws://localhost:" + port + "/ws",
            new WebSocketHttpHeaders(),
            connectHeaders,
            new StompSessionHandlerAdapter() {})
        .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
  }

  private static void subscribe(StompSession session, Long roomId, BlockingQueue<String> received)
      throws InterruptedException {
    session.subscribe(
        "/topic/chat-rooms/" + roomId,
        new StompFrameHandler() {
          @Override
          public Type getPayloadType(StompHeaders headers) {
            return String.class;
          }

          @Override
          public void handleFrame(StompHeaders headers, Object payload) {
            received.add((String) payload);
          }
        });
    // 구독은 비동기로 등록된다. 등록 전에 보낸 메시지는 받을 수 없어 잠시 기다린다
    Thread.sleep(500);
  }

  @Test
  @DisplayName("공연에서 빠진 팀 멤버는 이미 맺은 구독으로 새 메시지를 받지 못하고, 남은 팀은 계속 받는다")
  void removedTeamStopsReceiving() throws Exception {
    BlockingQueue<String> removedTeamReceived = new LinkedBlockingQueue<>();
    BlockingQueue<String> hostReceived = new LinkedBlockingQueue<>();
    subscribe(connect(participants.inquirerUser()), roomId, removedTeamReceived);
    subscribe(connect(participants.inquirerMember()), roomId, removedTeamReceived);
    subscribe(connect(participants.hostUser()), roomId, hostReceived);

    concertService.removeTeam(concertId, participants.inquirerBand(), participants.hostUser());
    chatMessageService.send(
        roomId, participants.hostUser(), new ChatMessageSendRequest("빠진 뒤", null));

    assertThat(hostReceived.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isNotNull();
    Thread.sleep(QUIET_MILLIS);
    assertThat(removedTeamReceived).isEmpty();
  }

  @Test
  @DisplayName("빠진 팀과 남은 팀에 함께 속한 회원은 남은 팀 권한으로 계속 받는다")
  void memberOfRemainingTeamKeepsReceiving() throws Exception {
    // 문의 밴드 팀원을 주최 밴드에도 넣는다
    bandMemberRepository.save(
        BandMember.member(
            bandRepository.findById(participants.hostBand()).orElseThrow(),
            userRepository.findById(participants.inquirerMember()).orElseThrow(),
            LocalDateTime.now()));
    BlockingQueue<String> received = new LinkedBlockingQueue<>();
    subscribe(connect(participants.inquirerMember()), roomId, received);

    concertService.removeTeam(concertId, participants.inquirerBand(), participants.hostUser());
    chatMessageService.send(
        roomId, participants.hostUser(), new ChatMessageSendRequest("남은 팀", null));

    assertThat(received.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isNotNull();
  }

  @Test
  @DisplayName("밴드에서 내보낸 팀원은 이미 맺은 구독으로 새 메시지를 받지 못하고, 대표자는 계속 받는다")
  void removedMemberStopsReceiving() throws Exception {
    BlockingQueue<String> memberReceived = new LinkedBlockingQueue<>();
    BlockingQueue<String> leaderReceived = new LinkedBlockingQueue<>();
    subscribe(connect(participants.inquirerMember()), roomId, memberReceived);
    subscribe(connect(participants.inquirerUser()), roomId, leaderReceived);

    bandTeamService.removeMember(
        participants.inquirerUser(), participants.inquirerBand(), participants.inquirerMember());
    chatMessageService.send(
        roomId, participants.hostUser(), new ChatMessageSendRequest("내보낸 뒤", null));

    assertThat(leaderReceived.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isNotNull();
    Thread.sleep(QUIET_MILLIS);
    assertThat(memberReceived).isEmpty();
  }

  @Test
  @DisplayName("탈퇴한 회원은 이미 맺은 구독으로 새 메시지를 받지 못하고, 같은 밴드 대표자는 계속 받는다")
  void withdrawnUserStopsReceiving() throws Exception {
    BlockingQueue<String> withdrawnReceived = new LinkedBlockingQueue<>();
    BlockingQueue<String> leaderReceived = new LinkedBlockingQueue<>();
    subscribe(connect(participants.inquirerMember()), roomId, withdrawnReceived);
    subscribe(connect(participants.inquirerUser()), roomId, leaderReceived);

    userWithdrawalService.withdraw(participants.inquirerMember());
    chatMessageService.send(
        roomId, participants.hostUser(), new ChatMessageSendRequest("탈퇴한 뒤", null));

    assertThat(leaderReceived.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isNotNull();
    Thread.sleep(QUIET_MILLIS);
    assertThat(withdrawnReceived).isEmpty();
  }

  @Test
  @DisplayName("구독 요청과 팀 빼기 요청이 동시에 와도 두 요청 모두 오류 없이 끝나고 팀은 빠진다")
  void concurrentSubscribeAndRemove() throws Exception {
    StompSession session = connect(participants.inquirerUser());
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      Future<?> subscribing =
          executor.submit(
              () -> {
                start.await();
                return session.subscribe(
                    "/topic/chat-rooms/" + roomId, new StompSessionHandlerAdapter() {});
              });
      Future<?> removing =
          executor.submit(
              () -> {
                start.await();
                concertService.removeTeam(
                    concertId, participants.inquirerBand(), participants.hostUser());
                return null;
              });
      start.countDown();
      // 어느 쪽이든 예외가 나면 get()에서 드러난다
      subscribing.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
      removing.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    } finally {
      executor.shutdownNow();
    }

    assertThat(
            concertTeamRepository.findByConcertIdAndBandId(concertId, participants.inquirerBand()))
        .get()
        .extracting(ConcertTeam::getStatus)
        .isEqualTo(ConcertTeamStatus.KICKED);
  }

  @Test
  @DisplayName("대표자를 위임하면 이전 대표자의 문의방 구독은 끊기고, 팀원으로 남은 공연 채팅방은 계속 받는다")
  void previousLeaderStopsReceivingInquiryRoom() throws Exception {
    BlockingQueue<String> inquiryReceived = new LinkedBlockingQueue<>();
    BlockingQueue<String> concertReceived = new LinkedBlockingQueue<>();
    StompSession session = connect(participants.inquirerUser());
    subscribe(session, inquiryRoomId, inquiryReceived);
    subscribe(session, roomId, concertReceived);

    bandTeamService.delegateLeader(
        participants.inquirerUser(), participants.inquirerBand(), participants.inquirerMember());
    // 위임 안내 메시지는 구독이 끊기기 전에 도착할 수 있어 비우고 확인한다
    Thread.sleep(QUIET_MILLIS);
    inquiryReceived.clear();
    concertReceived.clear();

    chatMessageService.send(
        inquiryRoomId, participants.hostUser(), new ChatMessageSendRequest("위임 뒤 문의방", null));
    chatMessageService.send(
        roomId, participants.hostUser(), new ChatMessageSendRequest("위임 뒤 공연 채팅방", null));

    assertThat(concertReceived.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isNotNull();
    Thread.sleep(QUIET_MILLIS);
    assertThat(inquiryReceived).isEmpty();
  }

  @Test
  @DisplayName("문의방을 나가면 나간 쪽이 열어 둔 구독은 끊기고, 상대는 계속 받는다 (#22)")
  void leftSideStopsReceiving() throws Exception {
    BlockingQueue<String> leftReceived = new LinkedBlockingQueue<>();
    BlockingQueue<String> hostReceived = new LinkedBlockingQueue<>();
    subscribe(connect(participants.inquirerUser()), inquiryRoomId, leftReceived);
    subscribe(connect(participants.hostUser()), inquiryRoomId, hostReceived);

    chatRoomUserStateService.leave(inquiryRoomId, participants.inquirerUser());
    // 구독을 끊는 프레임은 비동기로 브로커에 들어간다. 처리될 때까지 기다린다
    Thread.sleep(QUIET_MILLIS);
    // 상대가 나간 방은 보내기가 막히므로(CHAT_014), 서비스를 거치지 않고 토픽에 직접 보내 구독이 남았는지 본다
    messagingTemplate.convertAndSend("/topic/chat-rooms/" + inquiryRoomId, "나간 뒤");

    assertThat(hostReceived.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isNotNull();
    Thread.sleep(QUIET_MILLIS);
    assertThat(leftReceived).isEmpty();
  }
}
