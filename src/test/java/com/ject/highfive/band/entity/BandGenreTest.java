package com.ject.highfive.band.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.code.entity.GenreCode;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BandGenreTest {

  @Test
  @DisplayName("코드는 행 순서대로, 직접 입력 값은 ETC 행의 값이고 ETC가 없으면 null")
  void codesAndCustomName() {
    List<BandGenre> rows =
        List.of(
            new BandGenre(null, GenreCode.ROCK, null), new BandGenre(null, GenreCode.ETC, "시티팝"));

    assertThat(BandGenre.codesOf(rows)).containsExactly(GenreCode.ROCK, GenreCode.ETC);
    assertThat(BandGenre.customNameOf(rows)).isEqualTo("시티팝");
    assertThat(BandGenre.customNameOf(List.of(rows.get(0)))).isNull();
    assertThat(BandGenre.customNameOf(List.of())).isNull();
  }

  @Test
  @DisplayName("값 없이 저장된 ETC 행이어도 null을 돌려준다")
  void etcWithoutCustomName() {
    List<BandGenre> rows = List.of(new BandGenre(null, GenreCode.ETC, null));

    assertThat(BandGenre.customNameOf(rows)).isNull();
  }
}
