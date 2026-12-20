package com.ject.highfive;

import com.ject.highfive.support.ApiIntegrationTest;
import org.junit.jupiter.api.Test;

// API 통합 테스트들과 같은 Spring 컨텍스트를 공유해 중복 부팅을 막는다
@ApiIntegrationTest
class HighFiveApplicationTests {

  @Test
  void contextLoads() {}
}
