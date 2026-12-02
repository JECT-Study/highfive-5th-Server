package com.ject.highfive.code.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.recruit.entity.WantedCareerLevel;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CareerLevelTest {

  // 팀 검색이 공고 필터 값(WantedCareerLevel)을 CareerLevel.valueOf로 바꾸므로 두 목록이 어긋나면 안 된다
  @Test
  @DisplayName("밴드 연주 기간은 공고의 원하는 연주 기간에서 ANY(무관)만 뺀 값·순서와 같다 (결정 #42)")
  void sameValuesAsWantedCareerLevelWithoutAny() {
    assertThat(Arrays.stream(CareerLevel.values()).map(Enum::name))
        .containsExactlyElementsOf(
            Arrays.stream(WantedCareerLevel.values())
                .filter(level -> level != WantedCareerLevel.ANY)
                .map(Enum::name)
                .toList());
  }
}
