package com.ject.highfive.concert.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GenreTest {

  @Test
  @DisplayName("코드 이름 목록은 입력 순서대로이고, null 목록과 null 원소는 건너뛴다")
  void namesOfSkipsNulls() {
    assertThat(Genre.namesOf(List.of(Genre.ROCK, Genre.ETC))).containsExactly("ROCK", "ETC");
    assertThat(Genre.namesOf(Arrays.asList(Genre.ROCK, null))).containsExactly("ROCK");
    assertThat(Genre.namesOf(null)).isEmpty();
  }
}
