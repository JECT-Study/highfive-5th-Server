package com.ject.highfive.concert.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.concert.dto.LineupResponse;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.entity.SetlistSongType;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlIntegrationTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// 팀·곡이 늘어도 라인업 조회의 쿼리 수가 늘지 않는지(N+1 없음) 실제 MySQL에서 센다 (스펙 4.6).
// 공연 1 + 멤버 확인 2 + 팀 1 + 밴드 1 + 장르 1 + 곡 1 = 7
@MySqlIntegrationTest
class ConcertQueryServiceQueryCountTest {

  @Autowired ConcertQueryService queryService;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired SetlistItemRepository setlistItemRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandGenreRepository bandGenreRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired UserRepository userRepository;
  @Autowired EntityManagerFactory entityManagerFactory;

  private User user;
  private Band hostBand;
  private final List<Band> createdBands = new ArrayList<>();

  @BeforeEach
  void saveHostBandAndLeader() {
    user = userRepository.saveAndFlush(User.signUp());
    hostBand = savedBand();
    bandMemberRepository.saveAndFlush(BandMember.leader(hostBand, user, LocalDateTime.now()));
  }

  @AfterEach
  void cleanUp() {
    setlistItemRepository.deleteAll();
    concertTeamRepository.deleteAll();
    concertRepository.deleteAll();
    bandMemberRepository.deleteAll();
    bandGenreRepository.deleteAll(
        bandGenreRepository.findAllByBandIdInOrderByIdAsc(
            createdBands.stream().map(Band::getId).toList()));
    bandRepository.deleteAll(createdBands);
    createdBands.clear();
    userRepository.delete(user);
  }

  private Band savedBand() {
    Band band = bandRepository.saveAndFlush(BandFixture.band());
    bandGenreRepository.saveAndFlush(new BandGenre(band, GenreCode.ROCK, null));
    bandGenreRepository.saveAndFlush(new BandGenre(band, GenreCode.INDIE, null));
    createdBands.add(band);
    return band;
  }

  // 주최 팀 + 게스트 팀, 팀마다 곡 4개
  private Concert saveConcertWithGuests(int guestCount) {
    Concert concert = concertRepository.saveAndFlush(ConcertFixture.concert(hostBand.getId()));
    saveTeamWithSongs(concert, hostBand.getId(), 1);
    for (int i = 0; i < guestCount; i++) {
      saveTeamWithSongs(concert, savedBand().getId(), i + 2);
    }
    return concert;
  }

  private void saveTeamWithSongs(Concert concert, Long bandId, int lineupOrder) {
    ConcertTeam team =
        concertTeamRepository.saveAndFlush(
            ConcertTeam.builder().concert(concert).bandId(bandId).lineupOrder(lineupOrder).build());
    for (int order = 1; order <= 4; order++) {
      setlistItemRepository.saveAndFlush(
          SetlistItem.builder()
              .concertTeamId(team.getId())
              .songType(SetlistSongType.ORIGINAL)
              .songTitle("곡" + order)
              .artist("아티스트")
              .playOrder(order)
              .build());
    }
  }

  private long statementsFor(Concert concert, int expectedTeams) {
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    boolean previouslyEnabled = statistics.isStatisticsEnabled();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    try {
      LineupResponse response = queryService.getLineup(concert.getId(), user.getId());
      assertThat(response.teams()).hasSize(expectedTeams);
      assertThat(response.teams())
          .allSatisfy(
              entry -> {
                assertThat(entry.band().genres()).containsExactly(GenreCode.ROCK, GenreCode.INDIE);
                assertThat(entry.band().genreCustomName()).isNull();
                assertThat(entry.setlistPreview()).containsExactly("곡1", "곡2", "곡3");
                assertThat(entry.setlistTotalCount()).isEqualTo(4);
              });
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(previouslyEnabled);
    }
  }

  @Test
  @DisplayName("팀 2개를 읽을 때와 5개를 읽을 때 쿼리 수가 같고 8번이다")
  void statementCountDoesNotGrowWithTeamCount() {
    Concert small = saveConcertWithGuests(1);
    Concert large = saveConcertWithGuests(4);

    long smallCount = statementsFor(small, 2);
    long largeCount = statementsFor(large, 5);

    // 공연, 멤버 확인(내 밴드·내 참여 팀), 팀, 밴드, 장르, 팀원 수, 곡
    assertThat(smallCount).isEqualTo(8);
    assertThat(largeCount).isEqualTo(smallCount);
  }
}
