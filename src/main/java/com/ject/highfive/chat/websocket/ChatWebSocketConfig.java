package com.ject.highfive.chat.websocket;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

// 채팅 실시간 전달 (JECT-82). 서버 → 클라이언트 방향만 쓴다. 보내기는 REST
// dev 서버가 한 대라 내장 simple broker를 쓴다. 여러 대가 되면 Redis 등으로 서버 간 전달이 필요하다
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class ChatWebSocketConfig implements WebSocketMessageBrokerConfigurer {

  public static final String ENDPOINT = "/ws";
  // Nginx proxy_read_timeout(60s)보다 짧아야 조용한 연결이 끊기지 않는다
  private static final long HEARTBEAT_MILLIS = 10_000;

  private final StompAuthChannelInterceptor stompAuthChannelInterceptor;

  @Override
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    // 앱은 Origin을 보내지 않고, 인증은 CONNECT의 토큰으로 하므로 Origin은 제한하지 않는다
    registry.addEndpoint(ENDPOINT).setAllowedOriginPatterns("*");
    registry.setErrorHandler(new StompErrorHandler());
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    // heartbeat를 보내려면 스케줄러가 필요하다. 빈으로 만들면 이 설정과 순환 참조가 생겨 여기서 만든다
    ThreadPoolTaskScheduler heartbeatScheduler = new ThreadPoolTaskScheduler();
    heartbeatScheduler.setPoolSize(1);
    heartbeatScheduler.setThreadNamePrefix("ws-heartbeat-");
    heartbeatScheduler.initialize();
    registry
        .enableSimpleBroker("/topic")
        .setHeartbeatValue(new long[] {HEARTBEAT_MILLIS, HEARTBEAT_MILLIS})
        .setTaskScheduler(heartbeatScheduler);
  }

  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.interceptors(stompAuthChannelInterceptor);
  }
}
