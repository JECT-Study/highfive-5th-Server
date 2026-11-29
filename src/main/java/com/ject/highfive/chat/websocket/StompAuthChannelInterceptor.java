package com.ject.highfive.chat.websocket;

import com.ject.highfive.chat.service.ChatRoomService;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.global.security.jwt.TokenType;
import java.security.Principal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

// 클라이언트가 보내는 STOMP 프레임을 확인한다.
// CONNECT: 액세스 토큰 검증. SUBSCRIBE: 채팅방 토픽만, 열람 권한이 있을 때. SEND: 막는다 (보내기는 REST)
// 여기서 던진 BusinessException은 StompErrorHandler가 에러 코드를 담은 ERROR 프레임으로 바꾼다
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

  private static final String BEARER_PREFIX = "Bearer ";
  private static final Pattern CHAT_ROOM_TOPIC =
      Pattern.compile("^" + ChatMessageBroadcaster.ROOM_TOPIC_PREFIX + "(\\d{1,18})$");

  private final JwtTokenProvider jwtTokenProvider;
  private final ChatRoomService chatRoomService;

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    StompHeaderAccessor accessor =
        MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    // heartbeat 등 명령이 없는 프레임
    if (accessor == null || accessor.getCommand() == null) {
      return message;
    }
    switch (accessor.getCommand()) {
      case CONNECT -> accessor.setUser(authenticate(accessor));
      case SUBSCRIBE -> checkSubscribe(accessor);
      case SEND -> throw new BusinessException(AuthErrorCode.FORBIDDEN);
      default -> {
        // DISCONNECT, UNSUBSCRIBE 등은 그대로 둔다
      }
    }
    return message;
  }

  // 토큰 검증 규칙은 HTTP(JwtAuthenticationFilter)와 같다. 만료 AUTH_002, 잘못된 토큰 AUTH_003
  private Principal authenticate(StompHeaderAccessor accessor) {
    String header = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
    if (header == null || header.isBlank()) {
      throw new BusinessException(AuthErrorCode.TOKEN_MISSING);
    }
    if (!header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
      throw new BusinessException(AuthErrorCode.INVALID_TOKEN);
    }
    Long userId =
        jwtTokenProvider.parse(header.substring(BEARER_PREFIX.length()).trim(), TokenType.ACCESS);
    return UsernamePasswordAuthenticationToken.authenticated(userId, null, List.of());
  }

  private void checkSubscribe(StompHeaderAccessor accessor) {
    Long userId = userIdOf(accessor.getUser());
    String destination = accessor.getDestination();
    Matcher matcher = destination == null ? null : CHAT_ROOM_TOPIC.matcher(destination);
    if (matcher == null || !matcher.matches()) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    chatRoomService.checkSubscribable(Long.valueOf(matcher.group(1)), userId);
  }

  // CONNECT에서 넣은 사용자. Spring이 같은 세션의 다음 프레임에 붙여 준다
  private static Long userIdOf(Principal user) {
    if (user instanceof UsernamePasswordAuthenticationToken authentication
        && authentication.getPrincipal() instanceof Long userId) {
      return userId;
    }
    throw new BusinessException(AuthErrorCode.TOKEN_MISSING);
  }
}
