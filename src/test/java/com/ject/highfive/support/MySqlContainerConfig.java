package com.ject.highfive.support;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.testcontainers.mysql.MySQLContainer;

// 테스트 컨텍스트가 달라도 같은 MySQL 8.4 컨테이너 하나를 공유한다.
// 로컬 ~/.testcontainers.properties에 testcontainers.reuse.enable=true가 있으면 실행 간에도 재사용된다.
// Flyway 마이그레이션 내용 해시를 라벨에 넣어 브랜치 전환·미머지 SQL 수정 시 새 컨테이너로 자동 전환한다.
// 해시가 바뀌어 남은 이전 컨테이너 확인·정리: docker ps -a --filter label=highfive.flyway.hash
// 데이터 디렉터리는 tmpfs(메모리)에 둔다. 이미지의 익명 볼륨이 컨테이너마다 쌓이는 것을 막고 I/O도 빨라진다
@TestConfiguration(proxyBeanMethods = false)
public class MySqlContainerConfig {

  private static final MySQLContainer MYSQL =
      new MySQLContainer("mysql:8.4")
          .withLabel("highfive.flyway.hash", flywayMigrationHash())
          .withTmpFs(Map.of("/var/lib/mysql", "rw"))
          .withReuse(true);

  @Bean(destroyMethod = "")
  @ServiceConnection
  MySQLContainer mysqlContainer() {
    return startedContainer();
  }

  private static synchronized MySQLContainer startedContainer() {
    if (!MYSQL.isRunning()) {
      try {
        MYSQL.start();
      } catch (RuntimeException e) {
        throw new IllegalStateException("MySQL 테스트 컨테이너를 시작하지 못했습니다. Docker 실행 여부를 확인하세요.", e);
      }
    }
    return MYSQL;
  }

  private static String flywayMigrationHash() {
    try {
      Resource[] resources =
          new PathMatchingResourcePatternResolver().getResources("classpath*:db/migration/*.sql");
      Arrays.sort(
          resources, Comparator.comparing(r -> r.getFilename() == null ? "" : r.getFilename()));
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      for (Resource resource : resources) {
        String name = resource.getFilename() == null ? "" : resource.getFilename();
        digest.update(name.getBytes(StandardCharsets.UTF_8));
        try (InputStream in = resource.getInputStream()) {
          digest.update(in.readAllBytes());
        }
      }
      return HexFormat.of().formatHex(digest.digest()).substring(0, 16);
    } catch (IOException | NoSuchAlgorithmException e) {
      throw new IllegalStateException("Flyway 마이그레이션 해시 계산 실패", e);
    }
  }
}
