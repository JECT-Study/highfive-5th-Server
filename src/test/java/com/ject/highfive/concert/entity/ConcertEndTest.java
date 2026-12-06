package com.ject.highfive.concert.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConcertEndTest {

  private static final LocalDate PERFORM_DATE = LocalDate.of(2026, 12, 20);

  private Concert concertOn(LocalDate performDate) {
    return Concert.builder()
        .hostBandId(3L)
        .createdBy(1L)
        .title("겨울 합동공연")
        .recruitTeamCount(3)
        .performDate(performDate)
        .genres(List.of(Genre.ROCK))
        .build();
  }

  @Test
  @DisplayName("공연 당일까지는 끝나지 않았고 다음 날부터 끝난 공연이다")
  void endsAfterPerformDate() {
    Concert concert = concertOn(PERFORM_DATE);

    assertThat(concert.hasEnded(PERFORM_DATE.minusDays(1))).isFalse();
    assertThat(concert.hasEnded(PERFORM_DATE)).isFalse();
    assertThat(concert.hasEnded(PERFORM_DATE.plusDays(1))).isTrue();
  }

  @Test
  @DisplayName("날짜 미정 공연은 끝나지 않은 공연이다")
  void undecidedDateNotEnded() {
    assertThat(concertOn(null).hasEnded(LocalDate.of(2999, 1, 1))).isFalse();
  }
}
