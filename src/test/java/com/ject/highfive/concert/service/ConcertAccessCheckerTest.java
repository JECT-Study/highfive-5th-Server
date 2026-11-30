package com.ject.highfive.concert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConcertAccessCheckerTest {

  private static final Long CONCERT_ID = 12L;
  private static final Long USER_ID = 7L;

  @Mock BandMemberRepository bandMemberRepository;
  @Mock ConcertTeamRepository concertTeamRepository;
  @InjectMocks ConcertAccessChecker checker;

  private void givenMyBands(Long... bandIds) {
    given(
            bandMemberRepository.findBandIdsByUserIdAndStatusAndBandStatus(
                USER_ID, BandMemberStatus.ACTIVE, BandStatus.ACTIVE))
        .willReturn(Set.of(bandIds));
  }

  private void givenJoinedTeams(Set<Long> askedBandIds, Long... joinedBandIds) {
    List<ConcertTeam> teams =
        Arrays.stream(joinedBandIds)
            .map(bandId -> ConcertTeam.builder().bandId(bandId).build())
            .toList();
    given(
            concertTeamRepository.findByConcertIdAndStatusAndBandIdIn(
                eq(CONCERT_ID), eq(ConcertTeamStatus.JOINED), eq(askedBandIds)))
        .willReturn(teams);
  }

  @Test
  @DisplayName("속한 밴드가 이 공연의 참여 팀이면 그 밴드 id를 돌려준다")
  void participantGetsBandIds() {
    givenMyBands(1L);
    givenJoinedTeams(Set.of(1L), 1L);

    assertThat(checker.findParticipantBandIds(CONCERT_ID, USER_ID)).containsExactly(1L);
  }

  @Test
  @DisplayName("속한 밴드가 참여 팀이 아니면 AUTH_005")
  void nonParticipantRejected() {
    givenMyBands(2L);
    givenJoinedTeams(Set.of(2L));

    assertThatThrownBy(() -> checker.findParticipantBandIds(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
  }

  @Test
  @DisplayName("어느 밴드에도 속하지 않으면 공연을 조회하지 않고 AUTH_005")
  void userWithoutBandRejected() {
    givenMyBands();

    assertThatThrownBy(() -> checker.findParticipantBandIds(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verifyNoInteractions(concertTeamRepository);
  }

  @Test
  @DisplayName("내 밴드가 둘이고 둘 다 참여 중이면 둘 다 돌려주고, 하나만 참여 중이면 그것만 돌려준다")
  void severalBandsOfUser() {
    givenMyBands(1L, 2L);

    givenJoinedTeams(Set.of(1L, 2L), 1L, 2L);
    assertThat(checker.findParticipantBandIds(CONCERT_ID, USER_ID))
        .containsExactlyInAnyOrder(1L, 2L);

    givenJoinedTeams(Set.of(1L, 2L), 2L);
    assertThat(checker.findParticipantBandIds(CONCERT_ID, USER_ID)).containsExactly(2L);
  }
}
