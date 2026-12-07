package com.ject.highfive.code.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CustomNamesTest {

  @Test
  @DisplayName("값이 있는 첫 항목을 돌려주고, 모두 null이거나 비었으면 null")
  void firstNonNull() {
    assertThat(CustomNames.firstOf(Arrays.asList(null, "시티팝", "재즈"))).isEqualTo("시티팝");
    assertThat(CustomNames.firstOf(Arrays.asList(null, null))).isNull();
    assertThat(CustomNames.firstOf(List.of())).isNull();
  }
}
