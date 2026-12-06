package com.ject.highfive.concert.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.dto.MyConcertResponse;
import com.ject.highfive.concert.dto.MyConcertType;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertStatus;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.global.config.ClockConfig;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlIntegrationTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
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

// 공연·내 팀이 늘어도 내 공연 목록의 쿼리 수가 늘지 않는지(N+1 없음) 실제 MySQL에서 센다.
// 내 밴드 1 + 공연 1 + 개수 1 + 내 팀 1 = 4.
// 페이지가 덜 차면 Spring Data가 개수 쿼리를 건너뛰므로 페이지 크기를 공연 수와 같게 둔다.
// 날짜 미정 정렬(nulls last)과 지난 공연 조회도 실제 MySQL에서 확인한다
@MySqlIntegrationTest
class MyConcertQueryServiceQueryCountTest {

  private static final LocalDateTime JOINED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);

  @Autowired MyConcertQueryService queryService;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired UserRepository userRepository;
  @Autowired EntityManagerFactory entityManagerFactory;

  private User user;
  private Band first;
  private Band second;
  private final List<Concert> concerts = new ArrayList<>();
  private final List<ConcertTeam> teams = new ArrayList<>();

  @BeforeEach
  void saveMyBands() {
    user = userRepository.saveAndFlush(User.signUp());
    first = bandRepository.saveAndFlush(BandFixture.band());
    second = bandRepository.saveAndFlush(BandFixture.band());
    bandMemberRepository.saveAndFlush(BandMember.leader(first, user, JOINED_AT));
    bandMemberRepository.saveAndFlush(BandMember.leader(second, user, JOINED_AT));
  }

  // 같은 컨테이너를 쓰는 다른 테스트의 데이터는 남겨 두고 이 테스트가 만든 것만 지운다
  @AfterEach
  void cleanUp() {
    concertTeamRepository.deleteAll(teams);
    concertRepository.deleteAll(concerts);
    for (Band band : List.of(first, second)) {
      bandMemberRepository
          .findByBandIdAndUserId(band.getId(), user.getId())
          .ifPresent(bandMemberRepository::delete);
    }
    bandRepository.deleteAll(List.of(first, second));
    userRepository.delete(user);
  }

  // 두 밴드가 함께 참여한 공연
  private void saveConcerts(int count) {
    for (int i = 0; i < count; i++) {
      Concert concert = concertRepository.saveAndFlush(ConcertFixture.concert(first.getId()));
      concerts.add(concert);
      teams.add(
          concertTeamRepository.saveAndFlush(
              ConcertTeam.builder().concert(concert).bandId(first.getId()).build()));
      teams.add(
          concertTeamRepository.saveAndFlush(
              ConcertTeam.builder().concert(concert).bandId(second.getId()).build()));
    }
  }

  private long statementsFor(int expectedConcerts) {
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    boolean previouslyEnabled = statistics.isStatisticsEnabled();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    try {
      PageResponse<MyConcertResponse> response =
          queryService.getMyConcerts(user.getId(), MyConcertType.ONGOING, 1, expectedConcerts);
      assertThat(response.content()).hasSize(expectedConcerts);
      assertThat(response.content()).allSatisfy(card -> assertThat(card.myBands()).hasSize(2));
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(previouslyEnabled);
    }
  }

  @Test
  @DisplayName("공연 1개를 읽을 때와 5개를 읽을 때 쿼리 수가 같고 4번이다")
  void statementCountDoesNotGrowWithConcertCount() {
    saveConcerts(1);
    long oneConcert = statementsFor(1);
    saveConcerts(4);
    long fiveConcerts = statementsFor(5);

    assertThat(oneConcert).isEqualTo(4);
    assertThat(fiveConcerts).isEqualTo(oneConcert);
  }

  private Concert concertOn(LocalDate performDate) {
    Concert concert =
        concertRepository.saveAndFlush(
            Concert.builder()
                .hostBandId(first.getId())
                .createdBy(1L)
                .title("날짜 " + performDate)
                .recruitTeamCount(3)
                .performDate(performDate)
                .genres(List.of(Genre.ROCK))
                .build());
    concerts.add(concert);
    teams.add(
        concertTeamRepository.saveAndFlush(
            ConcertTeam.builder().concert(concert).bandId(first.getId()).build()));
    return concert;
  }

  @Test
  @DisplayName("MySQL에서도 날짜 미정은 진행 중 맨 뒤, 지난 공연은 최근 순이고 ENDED다")
  void nullsLastAndPastOnMySql() {
    LocalDate today = LocalDate.now(ClockConfig.SERVER_ZONE);
    Concert undecided = concertOn(null);
    Concert later = concertOn(today.plusDays(7));
    Concert todayConcert = concertOn(today);
    Concert lastWeek = concertOn(today.minusWeeks(1));
    Concert yesterday = concertOn(today.minusDays(1));

    assertThat(queryService.getMyConcerts(user.getId(), MyConcertType.ONGOING, 1, 10).content())
        .extracting(MyConcertResponse::concertId)
        .containsExactly(todayConcert.getId(), later.getId(), undecided.getId());
    List<MyConcertResponse> past =
        queryService.getMyConcerts(user.getId(), MyConcertType.PAST, 1, 10).content();
    assertThat(past)
        .extracting(MyConcertResponse::concertId)
        .containsExactly(yesterday.getId(), lastWeek.getId());
    assertThat(past).allSatisfy(card -> assertThat(card.status()).isEqualTo(ConcertStatus.ENDED));
  }
}
