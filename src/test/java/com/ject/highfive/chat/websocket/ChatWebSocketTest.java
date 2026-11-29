package com.ject.highfive.chat.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.ject.highfive.chat.dto.ChatMessageSendRequest;
import com.ject.highfive.chat.dto.InquiryCreateRequest;
import com.ject.highfive.chat.service.ChatInquiryAnswerService;
import com.ject.highfive.chat.service.ChatMessageService;
import com.ject.highfive.chat.service.ChatRoomService;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.RecruitPostFixture;
import java.lang.reflect.Type;
import java.util.concurrent.BlockingQueue;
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
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

// 실제 서버에 STOMP로 연결해 저장된 메시지가 구독자에게 오는지 확인한다. 밴드는 임시 목록(밴드 N = 사용자 N)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ChatWebSocketTest {

  private static final Long HOST_USER = 3L;
  private static final Long INQUIRER_USER = 2L;
  private static final Long INQUIRER_BAND = 2L;
  private static final Long OUTSIDER_USER = 4L;
  private static final long TIMEOUT_SECONDS = 5;

  @Value("${local.server.port}")
  int port;

  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired ConcertRepository concertRepository;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired ChatRoomService chatRoomService;
  @Autowired ChatMessageService chatMessageService;
  @Autowired ChatInquiryAnswerService chatInquiryAnswerService;

  private WebSocketStompClient stompClient;

  @BeforeEach
  void setUp() {
    stompClient = new WebSocketStompClient(new StandardWebSocketClient());
    // 서버는 application/json으로 보낸다. 내용 형식과 상관없이 문자열로 받아 JsonPath로 읽는다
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

  private Long newRoomId() {
    Concert concert = concertRepository.save(ConcertFixture.concert());
    Long postId = recruitPostRepository.save(RecruitPostFixture.recruitPost(concert)).getId();
    return chatRoomService
        .createInquiry(INQUIRER_USER, new InquiryCreateRequest(postId, INQUIRER_BAND))
        .chatRoomId();
  }

  // errors에는 서버가 보낸 ERROR 프레임의 message 헤더(에러 코드)가 쌓인다
  private StompSession connect(Long userId, BlockingQueue<String> errors) throws Exception {
    StompHeaders connectHeaders = new StompHeaders();
    connectHeaders.add("Authorization", "Bearer " + jwtTokenProvider.createAccessToken(userId));
    return stompClient
        .connectAsync(
            "ws://localhost:" + port + "/ws",
            new WebSocketHttpHeaders(),
            connectHeaders,
            new StompSessionHandlerAdapter() {
              @Override
              public Type getPayloadType(StompHeaders headers) {
                return String.class;
              }

              @Override
              public void handleFrame(StompHeaders headers, Object payload) {
                errors.add(String.valueOf(headers.getFirst("message")));
              }
            })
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
  @DisplayName("상대가 보낸 메시지를 구독자가 실시간으로 받는다")
  void receiveTextMessage() throws Exception {
    Long roomId = newRoomId();
    BlockingQueue<String> received = new LinkedBlockingQueue<>();
    StompSession session = connect(INQUIRER_USER, new LinkedBlockingQueue<>());
    subscribe(session, roomId, received);

    chatMessageService.send(roomId, HOST_USER, new ChatMessageSendRequest("실시간 안녕", null));

    String json = received.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    assertThat(json).isNotNull();
    assertThat((String) JsonPath.read(json, "$.type")).isEqualTo("TEXT");
    assertThat((String) JsonPath.read(json, "$.content")).isEqualTo("실시간 안녕");
    assertThat(((Number) JsonPath.read(json, "$.chatRoomId")).longValue()).isEqualTo(roomId);
    assertThat(((Number) JsonPath.read(json, "$.senderUserId")).longValue()).isEqualTo(HOST_USER);
  }

  @Test
  @DisplayName("수락하면 수락 시스템 메시지를 실시간으로 받는다")
  void receiveAcceptedSystemMessage() throws Exception {
    Long roomId = newRoomId();
    BlockingQueue<String> received = new LinkedBlockingQueue<>();
    StompSession session = connect(INQUIRER_USER, new LinkedBlockingQueue<>());
    subscribe(session, roomId, received);

    chatInquiryAnswerService.accept(roomId, HOST_USER);

    String json = received.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    assertThat(json).isNotNull();
    assertThat((String) JsonPath.read(json, "$.type")).isEqualTo("SYSTEM");
    assertThat((String) JsonPath.read(json, "$.systemType")).isEqualTo("ACCEPTED");
  }

  @Test
  @DisplayName("방의 밴드 멤버가 아니면 구독할 수 없고 ERROR 프레임에 권한 오류 코드가 온다")
  void outsiderCannotSubscribe() throws Exception {
    Long roomId = newRoomId();
    BlockingQueue<String> errors = new LinkedBlockingQueue<>();
    StompSession session = connect(OUTSIDER_USER, errors);

    session.subscribe(
        "/topic/chat-rooms/" + roomId,
        new StompFrameHandler() {
          @Override
          public Type getPayloadType(StompHeaders headers) {
            return String.class;
          }

          @Override
          public void handleFrame(StompHeaders headers, Object payload) {}
        });

    assertThat(errors.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        .isEqualTo(AuthErrorCode.FORBIDDEN.getCode());
  }
}
