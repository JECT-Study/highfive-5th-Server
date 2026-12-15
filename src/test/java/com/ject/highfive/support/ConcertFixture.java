package com.ject.highfive.support;

import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.Genre;
import java.time.LocalDate;
import java.util.List;

// 여러 테스트가 같은 기본 공연을 쓴다: 주최 밴드 3, 공연 2999-12-20, 장르 ROCK
// Flyway로 스키마를 만드는 MySQL 테스트는 FK 때문에 주최 밴드를 먼저 저장하고 concert(hostBandId)를 쓴다
public final class ConcertFixture {

  public static final Long HOST_BAND_ID = 3L;

  private ConcertFixture() {}

  public static Concert concert() {
    return concert(HOST_BAND_ID);
  }

  public static Concert concert(Long hostBandId) {
    return Concert.builder()
        .hostBandId(hostBandId)
        .createdBy(1L)
        .title("겨울 합동공연")
        .recruitTeamCount(3)
        .performDate(LocalDate.of(2999, 12, 20))
        .genres(List.of(Genre.ROCK))
        .build();
  }

  // 2000-01-01에 끝난 공연. TestClock(2026-01-10)보다 과거다
  public static Concert endedConcert() {
    return Concert.builder()
        .hostBandId(HOST_BAND_ID)
        .createdBy(1L)
        .title("지난 합동공연")
        .recruitTeamCount(3)
        .performDate(LocalDate.of(2000, 1, 1))
        .genres(List.of(Genre.ROCK))
        .build();
  }
}
