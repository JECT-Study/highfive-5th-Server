package com.ject.highfive.concert.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MySqlRepositoryTest
class ConcertTeamRepositoryTest {

  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired BandRepository bandRepository;

  // 테스트가 쓰는 밴드 id. 주최 밴드 하나와 참여 팀 밴드 다섯
  private record Bands(Long host, Long team1, Long team2, Long team3, Long team4, Long team5) {}

  private Bands bands;

  @BeforeEach
  void saveBands() {
    bands =
        new Bands(
            savedBandId(),
            savedBandId(),
            savedBandId(),
            savedBandId(),
            savedBandId(),
            savedBandId());
  }

  private Long savedBandId() {
    return bandRepository.saveAndFlush(BandFixture.band()).getId();
  }

  private Concert savedConcert() {
    return concertRepository.saveAndFlush(ConcertFixture.concert(bands.host()));
  }

  private ConcertTeam savedTeam(Concert concert, Long bandId) {
    return concertTeamRepository.saveAndFlush(
        ConcertTeam.builder().concert(concert).bandId(bandId).build());
  }

  private ConcertTeam savedTeam(Concert concert, Long bandId, Integer lineupOrder) {
    return concertTeamRepository.saveAndFlush(
        ConcertTeam.builder().concert(concert).bandId(bandId).lineupOrder(lineupOrder).build());
  }

  @Test
  @DisplayName("합류 수에서 주최 팀, 나간 팀, 강퇴된 팀, 다른 공연의 팀은 빠진다")
  void countJoinedGuestTeams() {
    Concert concert = savedConcert();
    savedTeam(concert, bands.host());
    savedTeam(concert, bands.team1());
    savedTeam(concert, bands.team2());
    savedTeam(concert, bands.team3()).leave();
    savedTeam(concert, bands.team4()).kick();
    savedTeam(savedConcert(), bands.team1());
    concertTeamRepository.flush();

    assertThat(
            concertTeamRepository.countByConcertIdAndStatusAndBandIdNot(
                concert.getId(), ConcertTeamStatus.JOINED, bands.host()))
        .isEqualTo(2);
  }

  @Test
  @DisplayName("공연별 합류 팀 수는 주최 팀·나간 팀·강퇴된 팀을 빼고 세며, 팀이 없는 공연은 결과에 없다")
  void countGuestTeamsByConcertIds() {
    Concert first = savedConcert();
    savedTeam(first, bands.host());
    savedTeam(first, bands.team1());
    savedTeam(first, bands.team2());
    savedTeam(first, bands.team3()).leave();
    savedTeam(first, bands.team4()).kick();
    Concert second = savedConcert();
    savedTeam(second, bands.team1());
    Concert empty = savedConcert();
    savedTeam(savedConcert(), bands.team5()); // 목록에 없는 공연
    concertTeamRepository.flush();

    Map<Long, Long> counts =
        concertTeamRepository
            .countGuestTeamsByConcertIds(
                List.of(first.getId(), second.getId(), empty.getId()), ConcertTeamStatus.JOINED)
            .stream()
            .collect(
                Collectors.toMap(
                    JoinedTeamCount::getConcertId, JoinedTeamCount::getJoinedTeamCount));

    assertThat(counts).containsOnly(entry(first.getId(), 2L), entry(second.getId(), 1L));
  }

  @Test
  @DisplayName("라인업은 공연의 JOINED 팀만 찾고 나간 팀·강퇴된 팀·다른 공연의 팀은 빠진다")
  void findLineupJoinedOnly() {
    Concert concert = savedConcert();
    // 선언과 사용 사이가 멀어 Checkstyle(VariableDeclarationUsageDistance)을 피하려고 final
    final ConcertTeam hostTeam = savedTeam(concert, bands.host(), 1);
    final ConcertTeam guest = savedTeam(concert, bands.team1(), 2);
    savedTeam(concert, bands.team2(), 3).leave();
    savedTeam(concert, bands.team3(), 4).kick();
    savedTeam(savedConcert(), bands.team1(), 1);
    concertTeamRepository.flush();

    assertThat(concertTeamRepository.findLineup(concert.getId(), ConcertTeamStatus.JOINED))
        .extracting(ConcertTeam::getId)
        .containsExactly(hostTeam.getId(), guest.getId());
  }

  @Test
  @DisplayName("라인업은 순서 번호 오름차순이고, 번호가 없는 팀은 뒤에 저장 순서(id)로 나온다")
  void findLineupNullsLast() {
    Concert concert = savedConcert();
    final ConcertTeam noOrderFirst = savedTeam(concert, bands.team1());
    final ConcertTeam second = savedTeam(concert, bands.team2(), 2);
    final ConcertTeam noOrderSecond = savedTeam(concert, bands.team3());
    final ConcertTeam hostTeam = savedTeam(concert, bands.host(), 1);

    assertThat(concertTeamRepository.findLineup(concert.getId(), ConcertTeamStatus.JOINED))
        .extracting(ConcertTeam::getId)
        .containsExactly(
            hostTeam.getId(), second.getId(), noOrderFirst.getId(), noOrderSecond.getId());
  }

  private List<Long> joinedBandIds(Concert concert, Collection<Long> bandIds) {
    return concertTeamRepository
        .findByConcertIdAndStatusAndBandIdIn(concert.getId(), ConcertTeamStatus.JOINED, bandIds)
        .stream()
        .map(ConcertTeam::getBandId)
        .sorted()
        .toList();
  }

  @Test
  @DisplayName("밴드 중 이 공연의 JOINED 팀만 찾고 나간 팀·강퇴된 팀·다른 공연의 팀은 뺀다")
  void findJoinedTeamsOfBands() {
    Concert concert = savedConcert();
    savedTeam(concert, bands.team1());
    savedTeam(concert, bands.team2());
    savedTeam(concert, bands.team3()).leave();
    savedTeam(concert, bands.team4()).kick();
    savedTeam(savedConcert(), bands.team5());
    concertTeamRepository.flush();

    assertThat(joinedBandIds(concert, Set.of(bands.team1(), bands.team2(), 0L)))
        .containsExactly(bands.team1(), bands.team2());
    assertThat(joinedBandIds(concert, Set.of(bands.team3()))).isEmpty();
    assertThat(joinedBandIds(concert, Set.of(bands.team4()))).isEmpty();
    assertThat(joinedBandIds(concert, Set.of(bands.team5()))).isEmpty();
    assertThat(joinedBandIds(concert, Set.of(0L))).isEmpty();
  }

  @Test
  @DisplayName("JOINED 팀만 찾고 나간 팀은 못 찾는다")
  void findJoinedBandTeam() {
    Concert concert = savedConcert();
    ConcertTeam team = savedTeam(concert, bands.team1());

    assertThat(concertTeamRepository.findForUpdateJoined(concert.getId(), bands.team1()))
        .isPresent();
    assertThat(
            concertTeamRepository.findByConcertIdAndBandIdAndStatus(
                concert.getId(), bands.team1(), ConcertTeamStatus.JOINED))
        .isPresent();

    team.leave();
    concertTeamRepository.saveAndFlush(team);

    assertThat(concertTeamRepository.findForUpdateJoined(concert.getId(), bands.team1())).isEmpty();
    assertThat(
            concertTeamRepository.findByConcertIdAndBandIdAndStatus(
                concert.getId(), bands.team1(), ConcertTeamStatus.JOINED))
        .isEmpty();
  }
}
