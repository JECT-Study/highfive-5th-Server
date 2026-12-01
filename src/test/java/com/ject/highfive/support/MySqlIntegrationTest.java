package com.ject.highfive.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

// 실제 MySQL(Flyway + validate)에서 전체 컨텍스트가 필요한 동시성·쿼리 수·트랜잭션 테스트용.
// 이 어노테이션을 쓰는 테스트끼리 Spring 컨텍스트 하나와 싱글톤 MySQL 컨테이너를 공유한다
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@Import(MySqlContainerConfig.class)
@TestPropertySource(
    properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate"})
public @interface MySqlIntegrationTest {}
