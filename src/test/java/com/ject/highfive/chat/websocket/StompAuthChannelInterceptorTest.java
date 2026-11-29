package com.ject.highfive.chat.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.chat.service.ChatRoomService;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.global.security.jwt.TokenType;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class StompAuthChannelInterceptorTest {

  private final JwtTokenProvider jwtTokenProvider = mock(JwtTokenProvider.class);
  private final ChatRoomService chatRoomService = mock(ChatRoomService.class);
  private final MessageChannel channel = mock(MessageChannel.class);
  private final StompAuthChannelInterceptor interceptor =
      new StompAuthChannelInterceptor(jwtTokenProvider, chatRoomService);

  private static Message<byte[]> frame(StompHeaderAccessor accessor) {
    accessor.setLeaveMutable(true);
    return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
  }

  private static StompHeaderAccessor connect(String authorization) {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
    if (authorization != null) {
      accessor.addNativeHeader("Authorization", authorization);
    }
    return accessor;
  }

  private static StompHeaderAccessor subscribe(String destination, Long userId) {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
    accessor.setDestination(destination);
    if (userId != null) {
      accessor.setUser(UsernamePasswordAuthenticationToken.authenticated(userId, null, List.of()));
    }
    return accessor;
  }

  private static void assertErrorCode(Runnable call, AuthErrorCode expected) {
    assertThatThrownBy(call::run)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(expected);
  }

  @Test
  @DisplayName("CONNECT: 액세스 토큰이 맞으면 사용자를 세션에 넣는다")
  void connectSetsUser() {
    given(jwtTokenProvider.parse("good-token", TokenType.ACCESS)).willReturn(7L);

    Message<?> result = interceptor.preSend(frame(connect("Bearer good-token")), channel);

    StompHeaderAccessor accessor =
        MessageHeaderAccessor.getAccessor(result, StompHeaderAccessor.class);
    assertThat(accessor.getUser()).isInstanceOf(UsernamePasswordAuthenticationToken.class);
    assertThat(((UsernamePasswordAuthenticationToken) accessor.getUser()).getPrincipal())
        .isEqualTo(7L);
  }

  @Test
  @DisplayName("CONNECT: 토큰이 없으면 AUTH 토큰 없음, Bearer가 아니면 잘못된 토큰")
  void connectWithoutToken() {
    assertErrorCode(
        () -> interceptor.preSend(frame(connect(null)), channel), AuthErrorCode.TOKEN_MISSING);
    assertErrorCode(
        () -> interceptor.preSend(frame(connect("Basic abc")), channel),
        AuthErrorCode.INVALID_TOKEN);
  }

  @Test
  @DisplayName("CONNECT: 만료된 토큰은 JwtTokenProvider의 오류(AUTH_002)를 그대로 던진다")
  void connectExpiredToken() {
    given(jwtTokenProvider.parse("expired", TokenType.ACCESS))
        .willThrow(new BusinessException(AuthErrorCode.TOKEN_EXPIRED));

    assertErrorCode(
        () -> interceptor.preSend(frame(connect("Bearer expired")), channel),
        AuthErrorCode.TOKEN_EXPIRED);
  }

  @Test
  @DisplayName("SUBSCRIBE: 채팅방 토픽이면 열람 권한을 확인한다")
  void subscribeChatRoom() {
    interceptor.preSend(frame(subscribe("/topic/chat-rooms/5", 7L)), channel);

    verify(chatRoomService).checkSubscribable(5L, 7L);
  }

  @Test
  @DisplayName("SUBSCRIBE: 채팅방 토픽이 아니면 FORBIDDEN, 연결 사용자가 없으면 토큰 없음")
  void subscribeRejected() {
    assertErrorCode(
        () -> interceptor.preSend(frame(subscribe("/topic/other", 7L)), channel),
        AuthErrorCode.FORBIDDEN);
    assertErrorCode(
        () -> interceptor.preSend(frame(subscribe("/topic/chat-rooms/5", null)), channel),
        AuthErrorCode.TOKEN_MISSING);
    verifyNoInteractions(chatRoomService);
  }

  @Test
  @DisplayName("SEND: 보내기는 REST로만 하므로 막는다")
  void sendRejected() {
    StompHeaderAccessor send = StompHeaderAccessor.create(StompCommand.SEND);
    send.setDestination("/topic/chat-rooms/5");

    assertErrorCode(() -> interceptor.preSend(frame(send), channel), AuthErrorCode.FORBIDDEN);
  }
}
