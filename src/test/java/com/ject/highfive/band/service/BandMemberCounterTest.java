package com.ject.highfive.band.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.repository.ActiveMemberCount;
import com.ject.highfive.band.repository.BandMemberRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BandMemberCounterTest {

  private final BandMemberRepository bandMemberRepository = mock(BandMemberRepository.class);
  private final BandMemberCounter counter = new BandMemberCounter(bandMemberRepository);

  @Test
  @DisplayName("밴드 id가 비었거나 null이면 쿼리 없이 빈 결과")
  void emptyInputSkipsQuery() {
    assertThat(counter.countActiveMembers(List.of())).isEmpty();
    assertThat(counter.countActiveMembers(null)).isEmpty();

    verifyNoInteractions(bandMemberRepository);
  }

  @Test
  @DisplayName("ACTIVE 소속 수를 밴드 id별로 돌려준다")
  void mapsCountsByBandId() {
    given(bandMemberRepository.countByBandIds(List.of(1L, 2L), BandMemberStatus.ACTIVE))
        .willReturn(List.of(count(1L, 3L), count(2L, 1L)));

    assertThat(counter.countActiveMembers(List.of(1L, 2L))).isEqualTo(Map.of(1L, 3, 2L, 1));
  }

  private static ActiveMemberCount count(Long bandId, Long memberCount) {
    return new ActiveMemberCount() {
      @Override
      public Long getBandId() {
        return bandId;
      }

      @Override
      public Long getMemberCount() {
        return memberCount;
      }
    };
  }
}
