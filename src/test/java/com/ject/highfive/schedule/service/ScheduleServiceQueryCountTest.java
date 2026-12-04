package com.ject.highfive.schedule.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.feed.entity.FeedScope;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.schedule.dto.ScheduleMonthResponse;
import com.ject.highfive.schedule.repository.ScheduleRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlIntegrationTest;
import com.ject.highfive.support.ScheduleFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Set;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// 일정이 늘어도 월간 조회의 쿼리 수가 늘지 않는지(N+1 없음) 실제 MySQL에서 센다 (스펙 3.6)
@MySqlIntegrationTest
class ScheduleServiceQueryCountTest {

  private static final YearMonth MONTH = YearMonth.of(2026, 12);

  @Autowired ScheduleService scheduleService;
  @Autowired ScheduleRepository scheduleRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired UserRepository userRepository;
  @Autowired EntityManagerFactory entityManagerFactory;

  private User user;
  private Band band;

  @BeforeEach
  void saveMemberOfParticipatingBand() {
    user = userRepository.saveAndFlush(User.signUp());
    band = bandRepository.saveAndFlush(BandFixture.band());
    bandMemberRepository.saveAndFlush(BandMember.leader(band, user, LocalDateTime.now()));
  }

  @AfterEach
  void cleanUp() {
    scheduleRepository.deleteAll();
    concertTeamRepository.deleteAll();
    concertRepository.deleteAll();
    bandMemberRepository.deleteAll();
    bandRepository.delete(band);
    userRepository.delete(user);
  }

  private Concert saveConcertWithSchedules(int count) {
    Concert concert = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId()));
    concertTeamRepository.saveAndFlush(
        ConcertTeam.builder().concert(concert).bandId(band.getId()).lineupOrder(1).build());
    for (int i = 0; i < count; i++) {
      scheduleRepository.saveAndFlush(
          ScheduleFixture.schedule(
              concert.getId(),
              user.getId(),
              LocalDate.of(2026, 12, 1 + i % 28),
              null,
              FeedVisibility.ALL,
              Set.of(band.getId())));
    }
    return concert;
  }

  private long statementsFor(Concert concert, int expectedSchedules) {
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    boolean previouslyEnabled = statistics.isStatisticsEnabled();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    try {
      ScheduleMonthResponse response =
          scheduleService.month(concert.getId(), user.getId(), MONTH, FeedScope.ALL);
      assertThat(response.schedules()).hasSize(expectedSchedules);
      assertThat(response.schedules())
          .allSatisfy(
              item -> {
                assertThat(item.bands()).hasSize(1);
                assertThat(item.author().userId()).isEqualTo(user.getId());
                assertThat(item.isMine()).isTrue();
              });
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(previouslyEnabled);
    }
  }

  @Test
  @DisplayName("일정이 2개일 때와 20개일 때 월간 조회의 쿼리 수가 같다")
  void statementCountDoesNotGrowWithScheduleCount() {
    Concert small = saveConcertWithSchedules(2);
    Concert large = saveConcertWithSchedules(20);

    long smallCount = statementsFor(small, 2);
    long largeCount = statementsFor(large, 20);

    assertThat(largeCount).isEqualTo(smallCount);
  }
}
