package com.ject.highfive.schedule.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.schedule.entity.Schedule;
import com.ject.highfive.schedule.entity.ScheduleKind;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.support.ScheduleFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

@MySqlRepositoryTest
class ScheduleRepositoryTest {

  private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
  private static final LocalDate TO = LocalDate.of(2026, 12, 31);

  @Autowired ScheduleRepository scheduleRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;
  @Autowired UserRepository userRepository;
  @Autowired TestEntityManager em;

  private Long concertId;
  private Long authorId;
  private Long bandA;
  private Long bandB;
  private Long otherBand;

  @BeforeEach
  void saveBase() {
    authorId = userRepository.saveAndFlush(User.signUp()).getId();
    bandA = bandRepository.saveAndFlush(BandFixture.band()).getId();
    bandB = bandRepository.saveAndFlush(BandFixture.band()).getId();
    otherBand = bandRepository.saveAndFlush(BandFixture.band()).getId();
    concertId = concertRepository.saveAndFlush(ConcertFixture.concert(bandA)).getId();
  }

  private Schedule save(
      Long concert, LocalDate date, LocalTime start, FeedVisibility visibility, Set<Long> bands) {
    return scheduleRepository.saveAndFlush(
        ScheduleFixture.schedule(concert, authorId, date, start, visibility, bands));
  }

  private static LocalDate dec(int day) {
    return LocalDate.of(2026, 12, day);
  }

  private long countBandRows(Long scheduleId) {
    return ((Number)
            em.getEntityManager()
                .createNativeQuery("select count(*) from schedule_bands where schedule_id = ?1")
                .setParameter(1, scheduleId)
                .getSingleResult())
        .longValue();
  }

  @Test
  @DisplayName("findVisible: 전체 공개 일정과 내 밴드가 공개 대상인 TEAM 일정만, 다른 팀 TEAM·다른 공연 일정은 뺀다")
  void findVisibleScopeAll() {
    Long otherConcert = concertRepository.saveAndFlush(ConcertFixture.concert(bandA)).getId();
    save(concertId, dec(5), null, FeedVisibility.TEAM, Set.of(otherBand)); // 다른 팀 TEAM 일정
    save(otherConcert, dec(5), null, FeedVisibility.ALL, Set.of(bandA)); // 다른 공연
    Long all = save(concertId, dec(6), null, FeedVisibility.ALL, Set.of(otherBand)).getId();
    Long mineTeam = save(concertId, dec(5), null, FeedVisibility.TEAM, Set.of(bandA)).getId();

    List<Schedule> result =
        scheduleRepository.findVisible(concertId, FROM, TO, Set.of(bandA), false);

    assertThat(result).extracting(Schedule::getId).containsExactly(mineTeam, all);
  }

  @Test
  @DisplayName("findVisible: teamOnly는 내 밴드가 bandIds에 있는 일정만(전체 공개여도 우리 팀이 쓴 것이면 포함)")
  void findVisibleTeamOnly() {
    Long mineAll = save(concertId, dec(5), null, FeedVisibility.ALL, Set.of(bandA)).getId();
    Long mineTeam =
        save(concertId, dec(6), null, FeedVisibility.TEAM, Set.of(bandA, otherBand)).getId();
    save(concertId, dec(7), null, FeedVisibility.ALL, Set.of(otherBand)); // 다른 팀이 쓴 전체 공개

    List<Schedule> result =
        scheduleRepository.findVisible(concertId, FROM, TO, Set.of(bandA), true);

    assertThat(result).extracting(Schedule::getId).containsExactly(mineAll, mineTeam);
  }

  @Test
  @DisplayName("findVisible: 일정이 내 두 밴드를 모두 가져도 한 번만 나온다(행 중복 없음)")
  void findVisibleDoesNotDuplicateRows() {
    Long id = save(concertId, dec(5), null, FeedVisibility.TEAM, Set.of(bandA, bandB)).getId();

    List<Schedule> result =
        scheduleRepository.findVisible(concertId, FROM, TO, Set.of(bandA, bandB), true);

    assertThat(result).extracting(Schedule::getId).containsExactly(id);
  }

  @Test
  @DisplayName("findVisible: 그 달 1일·말일은 들어오고 전달 말일·다음 달 1일은 빠진다")
  void findVisibleMonthBoundaries() {
    save(concertId, LocalDate.of(2026, 11, 30), null, FeedVisibility.ALL, Set.of(bandA));
    Long first = save(concertId, dec(1), null, FeedVisibility.ALL, Set.of(bandA)).getId();
    Long last = save(concertId, dec(31), null, FeedVisibility.ALL, Set.of(bandA)).getId();
    save(concertId, LocalDate.of(2027, 1, 1), null, FeedVisibility.ALL, Set.of(bandA));

    List<Schedule> result =
        scheduleRepository.findVisible(concertId, FROM, TO, Set.of(bandA), false);

    assertThat(result).extracting(Schedule::getId).containsExactly(first, last);
  }

  @Test
  @DisplayName("findVisible: 날짜 → 시작 시간(없으면 그 날의 맨 앞) → id 순")
  void findVisibleOrder() {
    Long late =
        save(concertId, dec(5), LocalTime.of(14, 0), FeedVisibility.ALL, Set.of(bandA)).getId();
    Long early =
        save(concertId, dec(5), LocalTime.of(9, 0), FeedVisibility.ALL, Set.of(bandA)).getId();
    Long noTime = save(concertId, dec(5), null, FeedVisibility.ALL, Set.of(bandA)).getId();
    Long sameTimeFirst =
        save(concertId, dec(6), LocalTime.of(9, 0), FeedVisibility.ALL, Set.of(bandA)).getId();
    Long sameTimeSecond =
        save(concertId, dec(6), LocalTime.of(9, 0), FeedVisibility.ALL, Set.of(bandA)).getId();

    List<Schedule> result =
        scheduleRepository.findVisible(concertId, FROM, TO, Set.of(bandA), false);

    assertThat(result)
        .extracting(Schedule::getId)
        .containsExactly(noTime, early, late, sameTimeFirst, sameTimeSecond);
  }

  @Test
  @DisplayName("findBandRows: 일정 id별 밴드 id를 한 번에 읽는다")
  void findBandRows() {
    Long one = save(concertId, dec(5), null, FeedVisibility.TEAM, Set.of(bandA, bandB)).getId();
    Long two = save(concertId, dec(6), null, FeedVisibility.ALL, Set.of(bandA)).getId();

    List<ScheduleRepository.ScheduleBand> rows = scheduleRepository.findBandRows(List.of(one, two));

    assertThat(rows)
        .extracting(
            ScheduleRepository.ScheduleBand::getScheduleId,
            ScheduleRepository.ScheduleBand::getBandId)
        .containsExactlyInAnyOrder(tuple(one, bandA), tuple(one, bandB), tuple(two, bandA));
  }

  @Test
  @DisplayName("일정을 지우면 schedule_bands의 딸린 행이 함께 사라진다 (D15 hard delete, FK CASCADE)")
  void deleteCascadesBandRows() {
    Schedule schedule = save(concertId, dec(5), null, FeedVisibility.TEAM, Set.of(bandA, bandB));
    assertThat(countBandRows(schedule.getId())).isEqualTo(2);

    scheduleRepository.delete(schedule);
    scheduleRepository.flush();

    assertThat(countBandRows(schedule.getId())).isZero();
  }

  @Test
  @DisplayName("update로 밴드를 줄이면 빠진 행이 지워지고, 날짜·시간·장소가 바뀐다")
  void updateReplacesFieldsAndBands() {
    Schedule schedule = save(concertId, dec(5), null, FeedVisibility.TEAM, Set.of(bandA, bandB));

    schedule.update(
        "리허설",
        ScheduleKind.REHEARSAL,
        dec(9),
        LocalTime.of(10, 0),
        null,
        null,
        null,
        FeedVisibility.TEAM,
        Set.of(bandA));
    scheduleRepository.saveAndFlush(schedule);
    em.clear();

    Schedule reloaded = scheduleRepository.findById(schedule.getId()).orElseThrow();
    assertThat(reloaded.getTitle()).isEqualTo("리허설");
    assertThat(reloaded.getDate()).isEqualTo(dec(9));
    assertThat(reloaded.getEndTime()).isNull();
    assertThat(reloaded.getPlace()).isNull();
    assertThat(reloaded.getBandIds()).containsExactly(bandA);
    assertThat(countBandRows(schedule.getId())).isEqualTo(1);
  }
}
