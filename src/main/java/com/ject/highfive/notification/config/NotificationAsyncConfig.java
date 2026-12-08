package com.ject.highfive.notification.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

// 알림 발송(알림 페이지 저장 + FCM 푸시)을 본 요청과 떼어 놓는 전용 스레드풀.
// 큐가 넘치면 요청 스레드에서 대신 실행하지 않고(CallerRunsPolicy 안 씀) 로그만 남기고 버린다.
// 알림 하나가 빠지는 것보다 본 요청이 느려지거나 실패하는 게 더 나쁘다.
// 테스트는 notification.async.enabled=false로 같은 스레드에서 바로 실행해 결과를 바로 확인한다.
// 같은 이름의 빈을 테스트에서 덮어쓰는 방식은 Boot가 기본으로 막으므로 설정값으로 나눈다
@Slf4j
@Configuration
@EnableAsync
public class NotificationAsyncConfig {

  public static final String EXECUTOR = "notificationExecutor";

  private static final int CORE_POOL_SIZE = 2;
  private static final int MAX_POOL_SIZE = 4;
  private static final int QUEUE_CAPACITY = 200;
  private static final int SHUTDOWN_WAIT_SECONDS = 10;

  @Bean(name = EXECUTOR)
  public TaskExecutor notificationExecutor(
      @Value("${notification.async.enabled:true}") boolean asyncEnabled) {
    if (!asyncEnabled) {
      return new SyncTaskExecutor();
    }
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(CORE_POOL_SIZE);
    executor.setMaxPoolSize(MAX_POOL_SIZE);
    executor.setQueueCapacity(QUEUE_CAPACITY);
    executor.setThreadNamePrefix("notification-");
    executor.setRejectedExecutionHandler(
        (task, pool) ->
            log.error(
                "알림 발송 대기열이 가득 차 알림 하나를 버렸습니다. active={}, queued={}",
                pool.getActiveCount(),
                pool.getQueue().size()));
    // 배포로 내려갈 때 대기 중인 알림을 잠깐 기다려 준다
    executor.setWaitForTasksToCompleteOnShutdown(true);
    executor.setAwaitTerminationSeconds(SHUTDOWN_WAIT_SECONDS);
    return executor;
  }
}
