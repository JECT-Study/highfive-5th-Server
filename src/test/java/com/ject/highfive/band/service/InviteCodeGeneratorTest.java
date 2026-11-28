package com.ject.highfive.band.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InviteCodeGeneratorTest {

  private final InviteCodeGenerator generator = new InviteCodeGenerator();

  @Test
  @DisplayName("방 코드는 영문 대문자+숫자 4자리이고 헷갈리는 0·O·1·I는 쓰지 않는다")
  void generatesFourCharCodes() {
    Set<String> codes = new HashSet<>();
    for (int i = 0; i < 1000; i++) {
      String code = generator.generate();
      assertThat(code).matches("^[A-HJ-NP-Z2-9]{4}$");
      codes.add(code);
    }
    // 100만 가지 중 1000개라 거의 겹치지 않는다
    assertThat(codes).hasSizeGreaterThan(990);
  }
}
