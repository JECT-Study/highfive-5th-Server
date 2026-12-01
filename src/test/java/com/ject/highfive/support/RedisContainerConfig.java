package com.ject.highfive.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;

// Redis를 쓰는 테스트용 컨테이너. 로컬 compose.yaml과 같은 메이저 버전을 쓴다 (Docker 필요).
// 테스트 컨텍스트 간 같은 컨테이너를 공유하고, 로컬 reuse 설정 시 실행 간에도 재사용된다
@TestConfiguration(proxyBeanMethods = false)
public class RedisContainerConfig {

  private static final int REDIS_PORT = 6379;

  private static final GenericContainer<?> REDIS =
      new GenericContainer<>("redis:7").withExposedPorts(REDIS_PORT).withReuse(true);

  static {
    REDIS.start();
  }

  @Bean(destroyMethod = "")
  @ServiceConnection(name = "redis")
  GenericContainer<?> redisContainer() {
    return REDIS;
  }
}
