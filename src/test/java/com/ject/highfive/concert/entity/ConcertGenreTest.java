package com.ject.highfive.concert.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConcertGenreTest {

  private Concert concert(List<Genre> genres, String customName) {
    return Concert.builder()
        .hostBandId(3L)
        .createdBy(1L)
        .title("겨울 합동공연")
        .recruitTeamCount(3)
        .genres(genres)
        .genreCustomName(customName)
        .build();
  }

  @Test
  @DisplayName("직접 입력 값은 ETC 행에만 보관하고, 장르는 enum 선언 순서로 돌려준다")
  void customNameIsKeptOnlyForEtc() {
    Concert concert = concert(List.of(Genre.ETC, Genre.ROCK), "시티팝");

    assertThat(concert.getGenres()).containsExactly(Genre.ROCK, Genre.ETC);
    assertThat(concert.getGenreCustomName()).isEqualTo("시티팝");
  }

  @Test
  @DisplayName("값 없이 저장된 기존 ETC 공연은 NPE 없이 null을 돌려준다")
  void etcWithoutCustomNameReturnsNull() {
    Concert concert = concert(List.of(Genre.ROCK, Genre.ETC), null);

    assertThat(concert.getGenres()).containsExactly(Genre.ROCK, Genre.ETC);
    assertThat(concert.getGenreCustomName()).isNull();
  }

  @Test
  @DisplayName("ETC가 없으면 값을 보내도 보관하지 않는다")
  void customNameIgnoredWithoutEtc() {
    Concert concert = concert(List.of(Genre.ROCK), "시티팝");

    assertThat(concert.getGenreCustomName()).isNull();
  }

  @Test
  @DisplayName("교체할 때 남는 코드의 행은 그대로 두고 ETC의 값만 바꾼다")
  void changeGenresKeepsExistingRowsAndUpdatesCustomName() {
    Concert concert = concert(List.of(Genre.ROCK, Genre.ETC), "시티팝");

    concert.changeGenres(List.of(Genre.ROCK, Genre.ETC, Genre.JAZZ), "뉴재즈");

    assertThat(concert.getGenres()).containsExactly(Genre.ROCK, Genre.JAZZ, Genre.ETC);
    assertThat(concert.getGenreCustomName()).isEqualTo("뉴재즈");
  }

  @Test
  @DisplayName("ETC를 빼면 직접 입력 값도 사라진다")
  void removingEtcDropsCustomName() {
    Concert concert = concert(List.of(Genre.ROCK, Genre.ETC), "시티팝");

    concert.changeGenres(List.of(Genre.ROCK), null);

    assertThat(concert.getGenres()).containsExactly(Genre.ROCK);
    assertThat(concert.getGenreCustomName()).isNull();
  }

  @Test
  @DisplayName("ETC를 새로 넣으면 그 값을 보관한다")
  void addingEtcStoresCustomName() {
    Concert concert = concert(List.of(Genre.ROCK), null);

    concert.changeGenres(List.of(Genre.ROCK, Genre.ETC), "시티팝");

    assertThat(concert.getGenreCustomName()).isEqualTo("시티팝");
  }

  @Test
  @DisplayName("같은 코드가 여러 번 와도 한 행만 둔다")
  void duplicateCodesAreMerged() {
    Concert concert = concert(List.of(Genre.ROCK, Genre.ROCK), null);

    assertThat(concert.getGenres()).containsExactly(Genre.ROCK);
  }

  @Test
  @DisplayName("빈 목록이나 null 원소는 거부하고 기존 장르를 바꾸지 않는다")
  void invalidGenresRejectedWithoutChange() {
    Concert concert = concert(List.of(Genre.ROCK), null);

    assertThatThrownBy(() -> concert.changeGenres(List.of(), null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> concert.changeGenres(Collections.singletonList(null), null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(concert.getGenres()).containsExactly(Genre.ROCK);
  }
}
