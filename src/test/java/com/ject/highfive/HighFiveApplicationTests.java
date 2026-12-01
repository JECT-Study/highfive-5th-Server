package com.ject.highfive;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

// API 통합 테스트들과 같은 Spring 컨텍스트를 공유해 중복 부팅을 막는다
@SpringBootTest
@AutoConfigureMockMvc
class HighFiveApplicationTests {

  @Test
  void contextLoads() {}
}
